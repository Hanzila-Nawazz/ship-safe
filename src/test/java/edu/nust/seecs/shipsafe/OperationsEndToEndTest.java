package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.execution.GuardedActionExecutor;
import edu.nust.seecs.shipsafe.execution.JavaFormatFixer;
import edu.nust.seecs.shipsafe.execution.JavacFixValidator;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.SavedLogFailureSource;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.policy.DslParser;
import edu.nust.seecs.shipsafe.policy.DslRuleEngine;
import edu.nust.seecs.shipsafe.policy.RuleSet;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationsEndToEndTest {

    @Test
    void endToEndSavedLogsThroughDslEngineToBoundedExecutionAndFollowUp() throws IOException, InterruptedException {
        RuleEngine engine = new DslRuleEngine(ShipSafe.loadPackagedRuleSet());
        SavedLogFailureSource fixtures = new SavedLogFailureSource(
                Path.of("src/test/resources/github-actions/demo-failures"));

        AtomicInteger reruns = new AtomicInteger(0);
        AtomicInteger prs = new AtomicInteger(0);
        GitHubActionsClient client = stubClient(reruns);

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                client,
                repo,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                new JavacFixValidator(),
                (r, base, branch, title, body, files) -> {
                    prs.incrementAndGet();
                    return "https://github.com/owner/repo/pull/99";
                },
                () -> Map.of("demo/Demo.java", "package demo;\nimport java.util.List;\nimport java.io.File;\npublic class Demo {}\n"),
                "main",
                2,
                seconds -> { });

        FailureEventQueue queue = new FailureEventQueue();
        try (IncidentWorkerPool pool = new IncidentWorkerPool(3, queue, engine, repo, executor::execute)) {
            pool.start();
            FailureEvent compile = fixtures.load("owner/repo", "run-compile", "compile-failure");
            FailureEvent missingSecret = fixtures.load("owner/repo", "run-secret", "missing-deploy-setting");
            FailureEvent timeout = new FailureEvent("owner/repo", "run-timeout", "build", "network_timeout", "build", 0, false, "timed out");
            FailureEvent format = new FailureEvent("owner/repo", "run-format", "build", "format_violation", "build", 0, false, "import order");
            FailureEvent unknown = new FailureEvent("owner/repo", "run-unknown", "build", "unrecognized_kind", "build", 0, false, "unknown error");

            assertTrue(queue.offer(compile));
            assertTrue(queue.offer(missingSecret));
            assertTrue(queue.offer(timeout));
            assertTrue(queue.offer(timeout)); // duplicate event
            assertTrue(queue.offer(format));
            assertTrue(queue.offer(unknown));
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));

            assertEquals(1, reruns.get());
            assertEquals(1, prs.get());
            assertEquals(1, pool.duplicateSkippedCount());
            assertEquals(RunStatus.ESCALATED, repo.find(new RunKey("owner/repo", "run-compile")).orElseThrow().status());
            assertEquals(RunStatus.ESCALATED, repo.find(new RunKey("owner/repo", "run-secret")).orElseThrow().status());
            assertEquals(RunStatus.RETRY_REQUESTED, repo.find(new RunKey("owner/repo", "run-timeout")).orElseThrow().status());
            assertEquals(RunStatus.REPAIR_PROPOSED, repo.find(new RunKey("owner/repo", "run-format")).orElseThrow().status());
            assertEquals(RunStatus.ESCALATED, repo.find(new RunKey("owner/repo", "run-unknown")).orElseThrow().status());

            executor.verifyFollowUp(new RunKey("owner/repo", "run-timeout"));
            assertEquals(RunStatus.RESOLVED, repo.find(new RunKey("owner/repo", "run-timeout")).orElseThrow().status());
        }
    }

    @Test
    void changingDslRuleChangesEndToEndDecision() {
        String customDsl = """
                rule NETWORK_TIMEOUT priority 70 when kind == "network_timeout" and attempts < 2
                    then escalate("Maintenance freeze: do not auto-retry timeouts.");
                """;
        RuleSet customRules = new DslParser().parse(customDsl).ruleSet().orElseThrow();
        RuleEngine customEngine = new DslRuleEngine(customRules);

        AtomicInteger reruns = new AtomicInteger(0);
        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                stubClient(reruns),
                repo,
                Map.of(),
                new JavacFixValidator(),
                (r, base, branch, title, body, files) -> "unused",
                Map::of,
                "main",
                2,
                seconds -> { });

        FailureEvent timeout = new FailureEvent("owner/repo", "run-custom", "build", "network_timeout", "build", 0, false, "timed out");
        ActionOutcome outcome = executor.execute(timeout, customEngine.evaluate(timeout));

        assertEquals(0, reruns.get(), "Modified DSL rule must escalate instead of retrying");
        assertEquals(RunStatus.ESCALATED, outcome.status());
        assertEquals("NETWORK_TIMEOUT", outcome.ruleName());
        assertTrue(outcome.action() instanceof Action.Escalate);
        assertTrue(outcome.summary().contains("Maintenance freeze"));
    }

    private static GitHubActionsClient stubClient(AtomicInteger reruns) {
        return new GitHubActionsClient() {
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

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(1 + reruns.get(), "completed", reruns.get() == 0 ? "failure" : "success");
            }
        };
    }
}
