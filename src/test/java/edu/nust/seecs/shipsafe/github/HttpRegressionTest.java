package edu.nust.seecs.shipsafe.github;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HttpRegressionTest {
    private static final String BASE = "https://api.example.invalid";

    @Test
    void listsJobsBeyondFirstHundred() throws Exception {
        String path = BASE + "/repos/owner/repo/actions/runs/42/jobs";
        String firstPage = IntStream.rangeClosed(1, 100)
                .mapToObj(i -> "{\"id\":" + i + ",\"name\":\"job-" + i + "\",\"conclusion\":\"success\"}")
                .collect(Collectors.joining(","));
        var transport = new StubHttpClient(request -> {
            if (request.uri().getQuery().contains("page=2")) {
                return new StubHttpClient.Reply(200,
                        "{\"total_count\":101,\"jobs\":[{\"id\":101,\"name\":\"failed\",\"conclusion\":\"failure\"}]}");
            }
            return new StubHttpClient.Reply(200, "{\"total_count\":101,\"jobs\":[" + firstPage + "]}",
                    Map.of("Link", List.of("<" + path + "?per_page=100&page=2>; rel=\"next\"")));
        });
        var client = new HttpGitHubActionsClient(BASE, "");
        transport.installInto(client);
        List<WorkflowJob> jobs = client.listRunJobs("owner/repo", "42");
        assertEquals(101, jobs.size());
        assertTrue(jobs.stream().anyMatch(job -> job.jobId().equals("101") && job.isFailure()));
    }

    @Test
    void rerunRejectsUnsuccessfulRedirect() throws Exception {
        var client = new HttpGitHubActionsClient(BASE, "");
        new StubHttpClient(request -> new StubHttpClient.Reply(302, ""))
                .installInto(client);
        assertThrows(GitHubAdapterException.class, () -> client.rerunFailedJobs("owner/repo", "42"));
    }

}
