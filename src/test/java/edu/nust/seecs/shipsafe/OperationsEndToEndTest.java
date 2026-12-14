package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.execution.FixValidator;
import edu.nust.seecs.shipsafe.execution.GuardedActionExecutor;
import edu.nust.seecs.shipsafe.execution.JavaFormatFixer;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.SavedLogFailureSource;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationsEndToEndTest {

    @Test
    void endToEndSavedLogsToBoundedExecutionAndFollowUp() throws InterruptedException {
        SavedLogFailureSource fixtures = new SavedLogFailureSource(Map.of(
                "compile-failure", "Broken.java:2: error: incompatible types",
                "missing-deploy-setting", "Required deployment secret TOKEN_X is missing",
                "network-timeout", "ConnectTimeoutException: timed out",
                "format-violation", "SpotlessCheck failed: import order violation",
                "unknown-error", "Some unrecognized failure"
        ));

        AtomicInteger reruns = new AtomicInteger(0);
        AtomicInteger prs = new AtomicInteger(0);
        GitHubActionsClient client = new GitHubActionsClient() {
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                return List.of();
            }

            @Override
            public String fetchJobLog(String repository, String jobId) {
                return "";
            }

            @Override
            public void rerunFailedJobs(String repository, String runId) {
                reruns.incrementAndGet();
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "success";
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                client,
                repo,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                proposal -> new FixValidator.ValidationResult(true, "javac ok"),
                (r, base, branch, title, body, files) -> {
                    prs.incrementAndGet();
                    return "https://github.com/owner/repo/pull/99";
                },
                () -> Map.of("src/Demo.java", "import java.util.List;\nimport java.io.File;\nclass Demo {}\n"),
                "main",
                2);

        FailureEventQueue queue = new FailureEventQueue();
        try (IncidentWorkerPool pool = new IncidentWorkerPool(
                3, queue, ShipSafe.baselineRuleEngine(), repo, executor::execute)) {
            pool.start();
            FailureEvent timeout = fixtures.load("owner/repo", "run-timeout", "network-timeout");
            assertTrue(queue.offer(timeout));
            assertTrue(queue.offer(timeout)); // duplicate event
            assertTrue(queue.offer(fixtures.load("owner/repo", "run-format", "format-violation")));
            assertTrue(queue.offer(fixtures.load("owner/repo", "run-secret", "missing-deploy-setting")));
            assertTrue(queue.offer(fixtures.load("owner/repo", "run-unknown", "unknown-error")));
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));

            assertEquals(1, reruns.get());
            assertEquals(1, prs.get());
            assertEquals(1, pool.duplicateSkippedCount());
            assertEquals(RunStatus.RETRY_REQUESTED, repo.find(new RunKey("owner/repo", "run-timeout")).orElseThrow().status());
            assertEquals(RunStatus.REPAIR_PROPOSED, repo.find(new RunKey("owner/repo", "run-format")).orElseThrow().status());
            assertEquals(RunStatus.ESCALATED, repo.find(new RunKey("owner/repo", "run-secret")).orElseThrow().status());
            assertEquals(RunStatus.ESCALATED, repo.find(new RunKey("owner/repo", "run-unknown")).orElseThrow().status());

            executor.verifyFollowUp(new RunKey("owner/repo", "run-timeout"));
            assertEquals(RunStatus.RESOLVED, repo.find(new RunKey("owner/repo", "run-timeout")).orElseThrow().status());
        }
    }
}
