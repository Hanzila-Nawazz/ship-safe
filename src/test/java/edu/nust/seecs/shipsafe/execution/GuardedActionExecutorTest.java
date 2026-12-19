package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.GitHubAdapterException;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardedActionExecutorTest {

    @Test
    void executesEligibleRetryAndObservesFollowUpSuccess() {
        AtomicInteger reruns = new AtomicInteger(0);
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

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(1 + reruns.get(), "completed", reruns.get() == 0 ? "failure" : "success");
            }
        };

        RunStateRepository repo = new RunStateRepository();
        AtomicInteger waitedSeconds = new AtomicInteger(0);
        GuardedActionExecutor executor = new GuardedActionExecutor(
                client,
                repo,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                proposal -> new FixValidator.ValidationResult(true, "ok"),
                (r, base, branch, title, body, files) -> "https://github.com/owner/repo/pull/1",
                Map::of,
                "main",
                GuardedActionExecutor.DEFAULT_MAX_RETRIES,
                seconds -> {
                    assertEquals(0, reruns.get(), "Delay must occur before calling rerunFailedJobs");
                    waitedSeconds.addAndGet(seconds);
                });

        FailureEvent event = new FailureEvent("owner/repo", "run-1", "build", "network_timeout", "build", 0, false, "timeout");
        Decision decision = new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "Transient timeout");

        ActionOutcome outcome = executor.execute(event, decision);
        assertEquals(RunStatus.RETRY_REQUESTED, outcome.status());
        assertEquals(30, waitedSeconds.get());
        assertEquals(1, reruns.get());

        ActionOutcome followUp = executor.verifyFollowUp(new RunKey("owner/repo", "run-1"));
        assertEquals(RunStatus.RESOLVED, followUp.status());
    }

    @Test
    void escalatesExhaustedRetryOrApiFailureWithoutRetrying() {
        AtomicInteger reruns = new AtomicInteger(0);
        GitHubActionsClient failingClient = new GitHubActionsClient() {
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
                throw new GitHubAdapterException(500, "Server error");
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "failure";
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                failingClient,
                repo,
                Map.of(),
                proposal -> new FixValidator.ValidationResult(true, "ok"),
                (r, base, branch, title, body, files) -> "unused",
                Map::of,
                "main",
                2,
                seconds -> { });

        FailureEvent exhausted = new FailureEvent("owner/repo", "run-2", "build", "network_timeout", "build", 2, false, "timeout");
        ActionOutcome capped = executor.execute(exhausted, new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "retry"));
        assertEquals(RunStatus.ESCALATED, capped.status());
        assertEquals(0, reruns.get());

        FailureEvent eligible = new FailureEvent("owner/repo", "run-3", "build", "network_timeout", "build", 0, false, "timeout");
        ActionOutcome apiErr = executor.execute(eligible, new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "retry"));
        assertEquals(RunStatus.ESCALATED, apiErr.status());
        assertTrue(apiErr.summary().contains("HTTP") || apiErr.summary().contains("failed"));
    }

    @Test
    void opensValidatedRepairPrOnSeparateBranchForAllowlistedJavaFormatFixer() {
        String messyJava = """
                package demo;
                import java.util.List;
                import java.io.IOException;
                
                public class Sample {
                    List<String> items;  \s
                }
                """;
        AtomicReference<String> openedBranch = new AtomicReference<>();
        AtomicReference<Map<String, String>> openedFiles = new AtomicReference<>();

        GitHubActionsClient dummyClient = new GitHubActionsClient() {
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
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "success";
            }

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(2, "completed", "success");
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                dummyClient,
                repo,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                proposal -> new FixValidator.ValidationResult(true, "javac clean"),
                (r, base, branch, title, body, files) -> {
                    assertEquals("main", base);
                    openedBranch.set(branch);
                    openedFiles.set(files);
                    return "https://github.com/owner/repo/pull/42";
                },
                () -> Map.of("src/Sample.java", messyJava),
                "main",
                2);

        FailureEvent event = new FailureEvent("owner/repo", "run-44", "format", "format_violation", "build", 0, false, "import order");
        Decision decision = new Decision("JAVA_FORMAT_VIOLATION", new Action.ProposeFix("java_format"), "Fix formatting");

        ActionOutcome outcome = executor.execute(event, decision);
        assertEquals(RunStatus.REPAIR_PROPOSED, outcome.status());
        assertEquals("shipsafe/fix-java-format-run-44", openedBranch.get());
        String fixed = openedFiles.get().get("src/Sample.java");
        assertTrue(fixed.indexOf("import java.io.IOException;") < fixed.indexOf("import java.util.List;"));
        assertFalse(fixed.contains("   \n"));
    }

    @Test
    void rejectsUnknownFixerAndFailedValidationWithoutOpeningPr() {
        AtomicInteger prsOpened = new AtomicInteger(0);
        GitHubActionsClient dummyClient = new GitHubActionsClient() {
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
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "failure";
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                dummyClient,
                repo,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                proposal -> new FixValidator.ValidationResult(false, "compile failed"),
                (r, base, branch, title, body, files) -> {
                    prsOpened.incrementAndGet();
                    return "should-not-open";
                },
                () -> Map.of("src/Sample.java", "import java.util.List;\nimport java.io.IOException;\n"),
                "main",
                2);

        FailureEvent unknownFixerEvent = new FailureEvent("owner/repo", "run-50", "build", "format_violation", "build", 0, false, "bad");
        ActionOutcome rejected = executor.execute(
                unknownFixerEvent,
                new Decision("CUSTOM", new Action.ProposeFix("arbitrary_shell"), "unsafe"));
        assertEquals(RunStatus.ESCALATED, rejected.status());
        assertEquals(0, prsOpened.get());

        FailureEvent failedValEvent = new FailureEvent("owner/repo", "run-51", "build", "format_violation", "build", 0, false, "bad");
        ActionOutcome failedValidation = executor.execute(
                failedValEvent,
                new Decision("JAVA_FORMAT_VIOLATION", new Action.ProposeFix("java_format"), "format"));
        assertEquals(RunStatus.ESCALATED, failedValidation.status());
        assertEquals(0, prsOpened.get());
    }

    @Test
    void keepsInProgressFollowUpPendingUntilFinished() {
        AtomicInteger polls = new AtomicInteger(0);
        AtomicInteger attempt = new AtomicInteger(1);
        GitHubActionsClient pollingClient = new GitHubActionsClient() {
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
                attempt.incrementAndGet();
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return polls.incrementAndGet() < 3 ? "in_progress" : "success";
            }

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                if (attempt.get() == 1) {
                    return new RunAttemptStatus(1, "completed", "failure");
                }
                String c = fetchRunConclusion(repository, runId);
                return new RunAttemptStatus(2, "in_progress".equals(c) ? "in_progress" : "completed", c);
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                pollingClient,
                repo,
                Map.of(),
                proposal -> new FixValidator.ValidationResult(true, "ok"),
                (r, base, branch, title, body, files) -> "unused",
                Map::of,
                "main",
                2,
                seconds -> { });

        FailureEvent event = new FailureEvent("owner/repo", "run-77", "build", "network_timeout", "build", 0, false, "timeout");
        executor.execute(event, new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "retry"));

        ActionOutcome stillPending = executor.verifyFollowUp(new RunKey("owner/repo", "run-77"));
        assertEquals(RunStatus.RETRY_REQUESTED, stillPending.status());
        assertEquals(RunStatus.RETRY_REQUESTED, repo.find(new RunKey("owner/repo", "run-77")).orElseThrow().status());

        ActionOutcome resolved = executor.verifyFollowUp(new RunKey("owner/repo", "run-77"), 3, 1);
        assertEquals(RunStatus.RESOLVED, resolved.status());
        assertEquals(RunStatus.RESOLVED, repo.find(new RunKey("owner/repo", "run-77")).orElseThrow().status());
    }

    @Test
    void javacValidatorCompilesRepairedJavaAndRejectsInvalidCode() {
        JavaFormatFixer fixer = new JavaFormatFixer();
        FixProposal validProposal = fixer.prepareFix(
                new FailureEvent("owner/repo", "run-88", "build", "format_violation", "build", 0, false, "format"),
                Map.of("demo/Sample.java", """
                        package demo;
                        import java.util.List;
                        import java.io.File;
                        public class Sample {
                            List<File> files;  \s
                        }
                        """));

        JavacFixValidator validator = new JavacFixValidator();
        FixValidator.ValidationResult ok = validator.validate(validProposal);
        assertTrue(ok.passed(), ok.message());

        FixProposal brokenProposal = new FixProposal(
                "java_format",
                "broken",
                Map.of("demo/Broken.java", "package demo; class Broken { int x = \"bad\"; }\n"));
        FixValidator.ValidationResult bad = validator.validate(brokenProposal);
        assertFalse(bad.passed());
        assertTrue(bad.message().contains("javac failed"));
    }

    @Test
    void waitsForExpectedNewAttemptWhenOldAttemptStillReportsFailure() {
        AtomicInteger polls = new AtomicInteger(0);
        AtomicInteger attempt = new AtomicInteger(1);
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
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return fetchRunAttemptStatus(repository, originalRunId).conclusion();
            }

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                int call = polls.incrementAndGet();
                if (call == 1) {
                    return new RunAttemptStatus(1, "completed", "failure");
                }
                if (call == 2) {
                    return new RunAttemptStatus(2, "in_progress", "in_progress");
                }
                return new RunAttemptStatus(2, "completed", "success");
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                client,
                repo,
                Map.of(),
                proposal -> new FixValidator.ValidationResult(true, "ok"),
                (r, base, branch, title, body, files) -> "unused",
                Map::of,
                "main",
                2,
                seconds -> { });

        FailureEvent event = new FailureEvent("owner/repo", "run-89", "build", "network_timeout", "build", 0, false, "timeout");
        executor.execute(event, new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "retry"));

        RunKey runKey = new RunKey("owner/repo", "run-89");
        ActionOutcome oldAttemptStillReported = executor.verifyFollowUp(runKey);
        assertEquals(RunStatus.RETRY_REQUESTED, oldAttemptStillReported.status());
        assertEquals(RunStatus.RETRY_REQUESTED, repo.find(runKey).orElseThrow().status());

        ActionOutcome resolved = executor.verifyFollowUp(runKey, 3, 1);
        assertEquals(RunStatus.RESOLVED, resolved.status());
        assertEquals(RunStatus.RESOLVED, repo.find(runKey).orElseThrow().status());
    }

    @Test
    void workerPoolWithGuardedExecutorDoesNotSuppressFirstClaimedAction() throws InterruptedException {
        AtomicInteger reruns = new AtomicInteger(0);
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

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(2, "completed", "success");
            }
        };

        RunStateRepository repo = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                client,
                repo,
                Map.of(),
                proposal -> new FixValidator.ValidationResult(true, "ok"),
                (r, base, branch, title, body, files) -> "unused",
                Map::of,
                "main",
                2,
                seconds -> { });

        FailureEventQueue queue = new FailureEventQueue();
        RuleEngine engine = event -> new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "Transient timeout");
        try (IncidentWorkerPool pool = new IncidentWorkerPool(2, queue, engine, repo, executor::execute)) {
            pool.start();
            assertTrue(queue.offer(new FailureEvent(
                    "owner/repo", "run-99", "build", "network_timeout", "build", 0, false, "timeout")));
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));
        }

        assertEquals(1, reruns.get(), "First claimed retry must execute once instead of being suppressed");
        var state = repo.find(new RunKey("owner/repo", "run-99")).orElseThrow();
        assertEquals(RunStatus.RETRY_REQUESTED, state.status());
        assertEquals(1, state.outcomes().size(), "Worker-dispatched execution must write exactly one audit entry");
    }
}
