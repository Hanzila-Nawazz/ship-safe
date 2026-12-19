package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.github.GitHubAdapterException;
import edu.nust.seecs.shipsafe.github.StubHttpClient;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RepairGatewayRegressionTest {
    private static final String BASE = "https://api.example.invalid";

    @Test
    void rejectedBranchCreationMustNotAllowFileWrites() throws Exception {
        var gateway = new HttpGitHubRepairGateway(BASE, "synthetic");
        var transport = new StubHttpClient(request -> {
            String path = request.uri().getPath();
            if (path.endsWith("/git/ref/heads/main")) {
                return new StubHttpClient.Reply(200, "{\"object\":{\"sha\":\"base\"}}");
            }
            if (path.endsWith("/git/refs")) {
                return new StubHttpClient.Reply(422, "{\"message\":\"Reference already exists\"}");
            }
            if (path.contains("/contents/")) {
                return new StubHttpClient.Reply(200, "{\"sha\":\"unrelated-existing-file\"}");
            }
            if (path.endsWith("/pulls")) {
                return new StubHttpClient.Reply(201, "{\"html_url\":\"https://example.invalid/pull/1\"}");
            }
            throw new AssertionError("Unexpected request: " + request);
        });
        transport.installInto(gateway);
        assertAll(
                () -> assertThrows(GitHubAdapterException.class, () -> gateway.openRepairPullRequest(
                        "owner/repo", "main", "shipsafe/fix-42", "title", "body",
                        Map.of("Sample.java", "class Sample {}"))),
                () -> assertFalse(transport.requests.stream().anyMatch(r -> r.method().equals("PUT")),
                        "Never commit to an unverified pre-existing repair branch"));
    }

    @Test
    void encodesSpacesInRepairFilePath() throws Exception {
        var gateway = new HttpGitHubRepairGateway(BASE, "synthetic");
        var transport = new StubHttpClient(request -> {
            String path = request.uri().getPath();
            if (path.endsWith("/git/ref/heads/main")) {
                return new StubHttpClient.Reply(200, "{\"object\":{\"sha\":\"base\"}}");
            }
            if (path.endsWith("/git/refs")) {
                return new StubHttpClient.Reply(201, "{}");
            }
            if (path.endsWith("/contents/source files/Sample.java")) {
                return new StubHttpClient.Reply(200, "{\"sha\":\"old\"}");
            }
            if (path.endsWith("/pulls")) {
                return new StubHttpClient.Reply(201, "{\"html_url\":\"https://example.invalid/pull/1\"}");
            }
            throw new AssertionError("Unexpected request: " + request);
        });
        transport.installInto(gateway);
        assertEquals("https://example.invalid/pull/1", assertDoesNotThrow(() -> gateway.openRepairPullRequest(
                "owner/repo", "main", "shipsafe/fix-42", "title", "body",
                Map.of("source files/Sample.java", "class Sample {}"))));
        assertTrue(transport.requests.stream().anyMatch(r -> r.method().equals("PUT")
                && r.uri().getRawPath().contains("source%20files")));
    }
}
