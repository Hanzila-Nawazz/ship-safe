package edu.nust.seecs.shipsafe.github;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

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
     */
    public HttpGitHubActionsClient(String token) {
        this(DEFAULT_API_BASE, token);
    }

    /**
     * Creates a client with an explicit API base URL and optional bearer token.
     *
     * @param apiBase base URL such as {@code https://api.github.com}
     * @param token optional GitHub token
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

    @Override
    public List<WorkflowJob> listRunJobs(String repository, String runId) {
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip() + "/jobs?per_page=100";
        HttpResponse<String> response = sendGet(url);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub jobs API returned HTTP " + response.statusCode() + " for run " + runId);
        }
        return parseJobsJson(response.body());
    }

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
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub rerun-failed-jobs returned HTTP " + response.statusCode() + " for run " + runId);
        }
    }

    @Override
    public String fetchRunConclusion(String repository, String runId) {
        return fetchRunAttemptStatus(repository, runId).conclusion();
    }

    @Override
    public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip();
        HttpResponse<String> response = sendGet(url);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub run API returned HTTP " + response.statusCode() + " for run " + runId);
        }
        try {
            JsonNode root = JSON.readTree(response.body());
            int runAttempt = Math.max(1, root.path("run_attempt").asInt(1));
            String status = root.path("status").asText("completed");
            JsonNode conclusionNode = root.get("conclusion");
            String conclusion = (conclusionNode == null || conclusionNode.isNull())
                    ? "in_progress"
                    : conclusionNode.asText("unknown");
            return new RunAttemptStatus(runAttempt, status, conclusion);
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
        if (repository == null || repository.isBlank() || !repository.contains("/")) {
            throw new IllegalArgumentException("repository must be in owner/name form");
        }
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(idName + " must not be blank");
        }
    }
}
