package edu.nust.seecs.shipsafe.execution;

import com.sun.net.httpserver.HttpServer;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepairFollowUpTest {
    @Test
    void observesOnlyTheWorkflowForTheMergedRepair() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger polls = new AtomicInteger();
        AtomicReference<String> workflowQuery = new AtomicReference<>();
        server.createContext("/repos/owner/repo/", exchange -> {
            String resource = exchange.getRequestURI().getPath();
            String body = switch (resource) {
                case "/repos/owner/repo/pulls/42" -> polls.get() == 0
                        ? """
                          {"merged":false,"state":"open","merge_commit_sha":"test-merge"}
                          """
                        : """
                          {"merged":true,"state":"closed","merge_commit_sha":"merged-repair"}
                          """;
                case "/repos/owner/repo/actions/runs/99" -> """
                        {"workflow_id":7,"status":"completed","conclusion":"failure"}
                        """;
                case "/repos/owner/repo/actions/workflows/7/runs" -> {
                    workflowQuery.set(exchange.getRequestURI().getQuery());
                    String unrelated = """
                            {"id":100,"head_branch":"main","head_sha":"unrelated","event":"push"}
                            """;
                    String correct = """
                            {"id":101,"head_branch":"main","head_sha":"merged-repair","event":"push"}
                            """;
                    yield "{\"workflow_runs\":[" + unrelated + (polls.get() > 1 ? "," + correct : "") + "]}";
                }
                case "/repos/owner/repo/actions/runs/101" -> polls.get() == 2
                        ? """
                          {"run_attempt":1,"status":"queued","conclusion":null}
                          """
                        : """
                          {"run_attempt":1,"status":"completed","conclusion":"success"}
                          """;
                default -> null;
            };
            try (exchange) {
                if (body == null || !"GET".equals(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                byte[] json = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, json.length);
                exchange.getResponseBody().write(json);
            }
        });
        server.start();
        try {
            String api = "http://127.0.0.1:" + server.getAddress().getPort();
            HttpGitHubRepairGateway realGateway = new HttpGitHubRepairGateway(api, "synthetic");
            RepairGateway gateway = new RepairGateway() {
                @Override
                public String openRepairPullRequest(String repository, String baseBranch, String repairBranch,
                        String title, String body, Map<String, String> updatedFiles) {
                    return "https://github.com/owner/repo/pull/42";
                }

                @Override
                public Optional<String> findMergedCommit(String repository, String pullRequest) {
                    return realGateway.findMergedCommit(repository, pullRequest);
                }
            };
            RunStateRepository repository = new RunStateRepository();
            GuardedActionExecutor executor = new GuardedActionExecutor(
                    new HttpGitHubActionsClient(api, ""), repository,
                    Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                    proposal -> new FixValidator.ValidationResult(true, "checked"), gateway,
                    () -> Map.of("Sample.java",
                            "import java.util.List;\nimport java.io.IOException;\nclass Sample {}\n"),
                    "main", 2, seconds -> { });
            FailureEvent event = new FailureEvent("owner/repo", "99", "lint", "format_violation",
                    "build", 0, false, "import order");
            RunKey incident = new RunKey(event.repository(), event.runId());

            ActionOutcome proposed = executor.execute(event, new Decision("JAVA_FORMAT_VIOLATION",
                    new Action.ProposeFix(JavaFormatFixer.FIXER_NAME), "fix import order"));
            assertEquals(RunStatus.REPAIR_PROPOSED, proposed.status());

            assertEquals(RunStatus.REPAIR_PROPOSED, executor.verifyFollowUp(incident).status());
            polls.incrementAndGet();
            assertEquals(RunStatus.REPAIR_PROPOSED, executor.verifyFollowUp(incident).status());
            assertEquals("event=push&branch=main&head_sha=merged-repair", workflowQuery.get());
            polls.incrementAndGet();
            assertEquals(RunStatus.REPAIR_PROPOSED, executor.verifyFollowUp(incident).status());

            polls.incrementAndGet();
            ActionOutcome resolved = executor.verifyFollowUp(incident);
            assertEquals(RunStatus.RESOLVED, resolved.status());
            assertTrue(resolved.summary().contains("run 101 attempt 1"));
            assertEquals(resolved, executor.verifyFollowUp(incident));
            assertEquals(2, repository.find(incident).orElseThrow().outcomes().size());
        } finally {
            server.stop(0);
        }
    }
}
