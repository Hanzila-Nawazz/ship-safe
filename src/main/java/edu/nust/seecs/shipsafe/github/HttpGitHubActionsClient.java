package edu.nust.seecs.shipsafe.github;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JDK {@link HttpClient}-based implementation of {@link GitHubActionsClient}
 * targeting the GitHub REST API v3.
 */
public final class HttpGitHubActionsClient implements GitHubActionsClient {

    private static final String DEFAULT_API_BASE = "https://api.github.com";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final Pattern JOB_OBJECT_PATTERN = Pattern.compile(
            "\\{\\s*\"id\"\\s*:\\s*(\\d+).*?\"name\"\\s*:\\s*\"([^\"]+)\".*?\"status\"\\s*:\\s*\"([^\"]*)\".*?\"conclusion\"\\s*:\\s*(null|\"[^\"]*\").*?\"run_attempt\"\\s*:\\s*(\\d+)",
            Pattern.DOTALL);

    private static final Pattern CONCLUSION_PATTERN = Pattern.compile(
            "\"conclusion\"\\s*:\\s*(null|\"[^\"]*\")");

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
        validateRepoAndId(repository, runId, "runId");
        String url = apiBase + "/repos/" + repository.strip() + "/actions/runs/" + runId.strip();
        HttpResponse<String> response = sendGet(url);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(
                    response.statusCode(),
                    "GitHub run API returned HTTP " + response.statusCode() + " for run " + runId);
        }
        Matcher matcher = CONCLUSION_PATTERN.matcher(response.body());
        if (matcher.find()) {
            String raw = matcher.group(1);
            if ("null".equals(raw)) {
                return "in_progress";
            }
            return raw.substring(1, raw.length() - 1);
        }
        return "unknown";
    }

    /**
     * Parses a GitHub Actions {@code /jobs} JSON payload into {@link WorkflowJob} values.
     *
     * @param json raw JSON body
     * @return immutable list of parsed jobs
     */
    static List<WorkflowJob> parseJobsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        List<WorkflowJob> jobs = new ArrayList<>();
        Matcher matcher = JOB_OBJECT_PATTERN.matcher(json);
        while (matcher.find()) {
            String id = matcher.group(1);
            String name = matcher.group(2);
            String status = matcher.group(3);
            String rawConclusion = matcher.group(4);
            String conclusion = "null".equals(rawConclusion)
                    ? ""
                    : rawConclusion.substring(1, rawConclusion.length() - 1);
            int attempt = Integer.parseInt(matcher.group(5));
            jobs.add(new WorkflowJob(id, name, status, conclusion, attempt, List.of()));
        }
        return List.copyOf(jobs);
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
