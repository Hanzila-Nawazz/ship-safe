package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.github.GitHubAdapterException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * {@link RepairGateway} backed by the GitHub REST API. Creates a dedicated
 * repair branch from {@code baseBranch}, commits updated files via the Contents API,
 * and opens a pull request for human review (never pushes to {@code baseBranch} or auto-merges).
 */
public final class HttpGitHubRepairGateway implements RepairGateway {

    private static final String DEFAULT_API_BASE = "https://api.github.com";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient httpClient;
    private final String apiBase;
    private final String token;

    /**
     * Creates a repair gateway using the public GitHub REST API.
     *
     * @param token GitHub token with {@code contents:write} and {@code pull_requests:write}
     * @throws IllegalArgumentException if token is blank
     * @implNote Precondition: valid non-blank token. Postcondition: configured public API gateway.
     */
    public HttpGitHubRepairGateway(String token) {
        this(DEFAULT_API_BASE, token);
    }

    /**
     * Creates a repair gateway with an explicit API base URL.
     *
     * @param apiBase GitHub REST API base URL
     * @param token GitHub token
     * @throws IllegalArgumentException if base or token is blank
     * @implNote Precondition: base and token are non-blank. Postcondition: configured gateway makes no request.
     */
    public HttpGitHubRepairGateway(String apiBase, String token) {
        if (apiBase == null || apiBase.isBlank()) {
            throw new IllegalArgumentException("apiBase must not be blank");
        }
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("token must not be blank for repair PRs");
        }
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
        this.token = token.strip();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
    }

    /** {@inheritDoc} */
    @Override
    public String openRepairPullRequest(
            String repository,
            String baseBranch,
            String repairBranch,
            String title,
            String body,
            Map<String, String> updatedFiles) {
        if (repairBranch.equals(baseBranch)) {
            throw new IllegalArgumentException("repairBranch must not equal protected baseBranch");
        }
        String baseSha = fetchBranchSha(repository, baseBranch);
        createBranchRef(repository, repairBranch, baseSha);

        for (Map.Entry<String, String> entry : updatedFiles.entrySet()) {
            commitFile(repository, repairBranch, entry.getKey(), entry.getValue(), title);
        }

        return createPullRequest(repository, baseBranch, repairBranch, title, body);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<String> findMergedCommit(String repository, String pullRequest) {
        String number = pullRequest.substring(pullRequest.lastIndexOf('/') + 1);
        if (!number.matches("[1-9][0-9]*")) {
            throw new GitHubAdapterException(-1, "Repair pull request number is missing");
        }
        HttpResponse<String> response = sendJson("GET",
                apiBase + "/repos/" + repository + "/pulls/" + number, null);
        if (response.statusCode() != 200) {
            throw new GitHubAdapterException(response.statusCode(), "Failed to read repair pull request " + number);
        }
        try {
            JsonNode pull = JSON.readTree(response.body());
            if (pull.path("merged").asBoolean(false)) {
                String commit = pull.path("merge_commit_sha").asText("");
                if (commit.isBlank()) {
                    throw new GitHubAdapterException(-1, "Merged repair pull request is missing its commit SHA");
                }
                return Optional.of(commit);
            }
            if ("closed".equals(pull.path("state").asText())) {
                throw new GitHubAdapterException(-1, "Repair pull request " + number + " was closed without merging");
            }
            return Optional.empty();
        } catch (IOException ex) {
            throw new GitHubAdapterException(-1, "Failed to parse repair pull request " + number, ex);
        }
    }

    private String fetchBranchSha(String repository, String branch) {
        HttpResponse<String> response = sendJson("GET",
                apiBase + "/repos/" + repository + "/git/ref/heads/" + branch, null);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(response.statusCode(),
                    "Failed to read base branch ref " + branch + " (HTTP " + response.statusCode() + ")");
        }
        try {
            JsonNode root = JSON.readTree(response.body());
            return root.path("object").path("sha").asText();
        } catch (IOException ex) {
            throw new GitHubAdapterException(-1, "Failed to parse branch ref JSON", ex);
        }
    }

    private void createBranchRef(String repository, String branch, String sha) {
        Map<String, Object> payload = Map.of("ref", "refs/heads/" + branch, "sha", sha);
        HttpResponse<String> response = sendJson("POST",
                apiBase + "/repos/" + repository + "/git/refs", payload);
        if (response.statusCode() != 201) {
            throw new GitHubAdapterException(response.statusCode(),
                    "Failed to create repair branch " + branch + " (HTTP " + response.statusCode() + ")");
        }
    }

    private void commitFile(String repository, String branch, String path, String content, String message) {
        String existingSha = fetchExistingFileSha(repository, branch, path);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("message", message);
        payload.put("content", Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8)));
        payload.put("branch", branch);
        if (existingSha != null && !existingSha.isBlank()) {
            payload.put("sha", existingSha);
        }
        HttpResponse<String> response = sendJson("PUT",
                apiBase + "/repos/" + repository + "/contents/" + encodePath(path), payload);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(response.statusCode(),
                    "Failed to commit " + path + " (HTTP " + response.statusCode() + ")");
        }
    }

    private static String encodePath(String path) {
        return Arrays.stream(path.split("/", -1))
                .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("/"));
    }

    private String fetchExistingFileSha(String repository, String branch, String path) {
        HttpResponse<String> response = sendJson("GET",
                apiBase + "/repos/" + repository + "/contents/" + encodePath(path) + "?ref=" + URLEncoder.encode(branch, StandardCharsets.UTF_8), null);
        if (response.statusCode() != 200) {
            return null;
        }
        try {
            return JSON.readTree(response.body()).path("sha").asText(null);
        } catch (IOException ex) {
            return null;
        }
    }

    private String createPullRequest(String repository, String base, String head, String title, String body) {
        Map<String, Object> payload = Map.of(
                "title", title,
                "head", head,
                "base", base,
                "body", body);
        HttpResponse<String> response = sendJson("POST",
                apiBase + "/repos/" + repository + "/pulls", payload);
        if (response.statusCode() >= 400) {
            throw new GitHubAdapterException(response.statusCode(),
                    "Failed to open pull request (HTTP " + response.statusCode() + ")");
        }
        try {
            return JSON.readTree(response.body()).path("html_url").asText("");
        } catch (IOException ex) {
            throw new GitHubAdapterException(-1, "Failed to parse pull request response", ex);
        }
    }

    private HttpResponse<String> sendJson(String method, String url, Object bodyPayload) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer " + token)
                    .header("User-Agent", "ShipSafe/0.1");
            if (bodyPayload == null) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                builder.header("Content-Type", "application/json");
                builder.method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(bodyPayload)));
            }
            return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GitHubAdapterException(-1, "GitHub repair API interrupted", ex);
        } catch (IOException ex) {
            throw new GitHubAdapterException(-1, "GitHub repair API transport error: " + ex.getMessage(), ex);
        }
    }
}
