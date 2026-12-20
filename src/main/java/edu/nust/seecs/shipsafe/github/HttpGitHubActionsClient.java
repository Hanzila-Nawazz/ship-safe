package edu.nust.seecs.shipsafe.github;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JDK {@link HttpClient}-based implementation of {@link GitHubActionsClient}
 * targeting the GitHub REST API v3.
 */
public final class HttpGitHubActionsClient implements GitHubActionsClient {

    private static final String DEFAULT_API_BASE = "https://api.github.com";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient httpClient;
    private final String apiBase;
    private final String token;

    /**
     * Creates a client using the public GitHub API base and an optional bearer token.
     *
     * @param token GitHub token (may be null or blank for public read-only queries)
     * @implNote Precondition: token may be absent. Postcondition: client configured for public API.
     */
    public HttpGitHubActionsClient(String token) {
        this(DEFAULT_API_BASE, token);
    }

    /**
     * Creates a client with an explicit API base URL and optional bearer token.
     *
     * @param apiBase base URL such as {@code https://api.github.com}
     * @param token optional GitHub token
     * @throws IllegalArgumentException if API base is blank
     * @implNote Precondition: API base is non-blank. Postcondition: configured client makes no request during construction.
     */
    public HttpGitHubActionsClient(String apiBase, String token) {
        if (apiBase == null || apiBase.isBlank()) {
            throw new IllegalArgumentException("apiBase must not be blank");
        }
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
        this.token = token == null ? "" : token.strip();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /** {@inheritDoc} */
    @Override
    public List<WorkflowJob> listRunJobs(String repository, String runId) {
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip() + "/jobs?per_page=100";
        List<WorkflowJob> jobs = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        while (url != null && visited.add(url)) {
            HttpResponse<String> response = sendGet(url);
            if (response.statusCode() != 200) {
                throw new GitHubAdapterException(response.statusCode(),
                        "GitHub jobs API returned HTTP " + response.statusCode() + " for run " + runId);
            }
            jobs.addAll(parseJobsJson(response.body()));
            url = nextPage(response, url);
        }
        return List.copyOf(jobs);
    }

    private static String nextPage(HttpResponse<String> response, String currentUrl) {
        for (String header : response.headers().allValues("Link")) {
            var matcher = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"").matcher(header);
            if (matcher.find()) {
                URI current = URI.create(currentUrl);
                URI next = current.resolve(matcher.group(1));
                if (!current.getScheme().equals(next.getScheme())
                        || !current.getAuthority().equals(next.getAuthority())) {
                    throw new GitHubAdapterException(-1, "Invalid jobs pagination origin");
                }
                return next.toString();
            }
        }
        return null;
    }

    /** {@inheritDoc} */
    @Override
    public String fetchJobLog(String repository, String jobId) {
        validateRepoAndId(repository, jobId, "jobId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/jobs/" + jobId.strip() + "/logs";
        HttpResponse<String> response = sendGet(url);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub job logs API returned HTTP " + response.statusCode() + " for job " + jobId);
        }
        return response.body() == null ? "" : response.body();
    }

    /** {@inheritDoc} */
    @Override
    public void rerunFailedJobs(String repository, String runId) {
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip() + "/rerun-failed-jobs";
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ShipSafe/0.1")
                .POST(HttpRequest.BodyPublishers.noBody());
        if (!token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = execute(builder.build());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub rerun-failed-jobs returned HTTP " + response.statusCode() + " for run " + runId);
        }
    }

    /** {@inheritDoc} */
    @Override
    public String fetchRunConclusion(String repository, String runId) {
        return fetchRunAttemptStatus(repository, runId).conclusion();
    }

    /** {@inheritDoc} */
    @Override
    public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
        JsonNode root = fetchRun(repository, runId);
        int runAttempt = Math.max(1, root.path("run_attempt").asInt(1));
        String status = root.path("status").asText("completed");
        String conclusion = root.path("conclusion").asText("in_progress");
        return new RunAttemptStatus(runAttempt, status, conclusion);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<String> findRepairRun(String repository, String originalRunId, String baseBranch,
            String mergeCommit) {
        String workflowId = fetchRun(repository, originalRunId).path("workflow_id").asText("");
        if (!workflowId.matches("[1-9][0-9]*")) {
            throw new GitHubAdapterException(-1, "Original run is missing its workflow ID");
        }
        String url = apiBase + "/repos/" + repository.strip() + "/actions/workflows/" + workflowId
                + "/runs?event=push&branch=" + URLEncoder.encode(baseBranch, StandardCharsets.UTF_8)
                + "&head_sha=" + URLEncoder.encode(mergeCommit, StandardCharsets.UTF_8);
        JsonNode root = readRunResponse(sendGet(url), "repair workflow for commit " + mergeCommit);
        for (JsonNode run : root.path("workflow_runs")) {
            String id = run.path("id").asText("");
            if (id.matches("[1-9][0-9]*") && !id.equals(originalRunId)
                    && baseBranch.equals(run.path("head_branch").asText())
                    && mergeCommit.equals(run.path("head_sha").asText())
                    && "push".equals(run.path("event").asText())) {
                return Optional.of(id);
            }
        }
        return Optional.empty();
    }

    private JsonNode fetchRun(String repository, String runId) {
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip();
        return readRunResponse(sendGet(url), "run " + runId);
    }

    private static JsonNode readRunResponse(HttpResponse<String> response, String description) {
        if (response.statusCode() != 200) {
            throw new GitHubAdapterException(response.statusCode(),
                    "GitHub run API returned HTTP " + response.statusCode() + " for " + description);
        }
        try {
            JsonNode body = JSON.readTree(response.body());
            if (body == null || !body.isObject()) {
                throw new GitHubAdapterException(-1, "Invalid GitHub run response for " + description);
            }
            return body;
        } catch (JsonProcessingException ex) {
            throw new GitHubAdapterException(-1, "Invalid JSON from GitHub run API: " + ex.getOriginalMessage(), ex);
        }
    }

    /**
     * Parses a GitHub Actions {@code /jobs} JSON payload into {@link WorkflowJob} values
     * using Jackson regardless of JSON property order.
     *
     * @param json raw JSON body
     * @return immutable list of parsed jobs
     */
    static List<WorkflowJob> parseJobsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = JSON.readTree(json);
            JsonNode jobsNode = root.get("jobs");
            if (jobsNode == null || !jobsNode.isArray()) {
                return List.of();
            }
            List<WorkflowJob> jobs = new ArrayList<>();
            for (JsonNode jobNode : jobsNode) {
                String id = jobNode.path("id").asText("");
                String name = jobNode.path("name").asText("");
                String status = jobNode.path("status").asText("");
                JsonNode conclusionNode = jobNode.get("conclusion");
                String conclusion = (conclusionNode == null || conclusionNode.isNull())
                        ? ""
                        : conclusionNode.asText("");
                int attempt = Math.max(1, jobNode.path("run_attempt").asInt(1));
                List<String> failedSteps = new ArrayList<>();
                JsonNode stepsNode = jobNode.get("steps");
                if (stepsNode != null && stepsNode.isArray()) {
                    for (JsonNode step : stepsNode) {
                        if ("failure".equalsIgnoreCase(step.path("conclusion").asText(""))) {
                            String stepName = step.path("name").asText("");
                            if (!stepName.isBlank()) {
                                failedSteps.add(stepName);
                            }
                        }
                    }
                }
                if (!id.isBlank() && !name.isBlank()) {
                    jobs.add(new WorkflowJob(id, name, status, conclusion, attempt, failedSteps));
                }
            }
            return List.copyOf(jobs);
        } catch (JsonProcessingException ex) {
            throw new GitHubAdapterException(-1, "Invalid JSON from GitHub jobs API: " + ex.getOriginalMessage(), ex);
        }
    }

    private HttpResponse<String> sendGet(String url) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ShipSafe/0.1")
                .GET();
        if (!token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }
        return execute(builder.build());
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GitHubAdapterException(-1, "GitHub API request interrupted", ex);
        } catch (IOException ex) {
            throw new GitHubAdapterException(-1, "GitHub API transport error: " + ex.getMessage(), ex);
        }
    }

    private static void validateRepoAndId(String repository, String id, String idName) {
        if (repository == null || repository.isBlank() || !repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("repository must be in owner/name form");
        }
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(idName + " must not be blank");
        }
    }
}
