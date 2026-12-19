package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.execution.*;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient.RunAttemptStatus;
import edu.nust.seecs.shipsafe.github.GitHubAdapterException;
import edu.nust.seecs.shipsafe.github.StubActionsClient;
import edu.nust.seecs.shipsafe.state.*;

import java.util.Map;
import java.util.concurrent.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExecutionRegressionTest {
    private static final RunKey KEY = new RunKey("owner/repo", "42");
    private static final Decision RETRY = new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "timeout");
    private static final Decision REPAIR = new Decision("FORMAT", new Action.ProposeFix("java_format"), "format");

    private static FailureEvent timeout(int attempts) {
        return new FailureEvent(KEY.repository(), KEY.runId(), "build", "network_timeout", "build",
                attempts, false, "Connection timed out");
    }

    private static GuardedActionExecutor executor(StubActionsClient client, RunStateRepository states) {
        return new GuardedActionExecutor(client, states, Map.of("java_format", new JavaFormatFixer()),
                new JavacFixValidator(), (r, b, h, t, d, f) -> "https://example.invalid/pull/1",
                () -> Map.of("Sample.java", "class Sample {}  \n"), "main", 2, seconds -> {});
    }

    @Test
    void staleEventCannotExceedLiveRetryCap() {
        StubActionsClient client = new StubActionsClient();
        client.snapshot = new RunAttemptStatus(3, "completed", "failure");
        var executor = executor(client, new RunStateRepository());
        var result = executor.execute(timeout(0), RETRY);
        assertEquals(0, client.reruns.get(), "The actual run already has two previous retries");
        assertEquals(RunStatus.ESCALATED, result.status());
    }

    @Test
    void duplicateDoesNotOverwritePendingRetryStatus() {
        StubActionsClient client = new StubActionsClient();
        RunStateRepository states = new RunStateRepository();
        var executor = executor(client, states);
        assertEquals(RunStatus.RETRY_REQUESTED, executor.execute(timeout(0), RETRY).status());
        executor.execute(timeout(0), RETRY);
        assertEquals(1, client.reruns.get());
        assertEquals(RunStatus.RETRY_REQUESTED, states.find(KEY).orElseThrow().status());
    }

    @Test
    void competingFollowUpCallsRecordCompletionOnlyOnce() throws Exception {
        CountDownLatch polling = new CountDownLatch(2);
        StubActionsClient client = new StubActionsClient() {
            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                if (snapshot.runAttempt() == 1) {
                    return snapshot;
                }
                polling.countDown();
                try {
                    // Also allows a fixed implementation to serialize calls.
                    polling.await(1, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(ex);
                }
                return snapshot;
            }
        };
        RunStateRepository states = new RunStateRepository();
        var executor = executor(client, states);
        assertEquals(RunStatus.RETRY_REQUESTED, executor.execute(timeout(0), RETRY).status());
        client.snapshot = new RunAttemptStatus(2, "completed", "success");
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> executor.verifyFollowUp(KEY));
            var second = workers.submit(() -> executor.verifyFollowUp(KEY));
            assertEquals(RunStatus.RESOLVED, first.get(5, TimeUnit.SECONDS).status());
            assertEquals(RunStatus.RESOLVED, second.get(5, TimeUnit.SECONDS).status());
            assertEquals(1, states.find(KEY).orElseThrow().outcomes().stream()
                    .filter(o -> o.ruleName().equals("FOLLOW_UP")).count());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void retryApiFailureDoesNotExposeCredentialInStoredAction() {
        String token = "ghp_synthetic1234567890";
        StubActionsClient client = new StubActionsClient() {
            @Override
            public void rerunFailedJobs(String repository, String runId) {
                throw new GitHubAdapterException(403, "Authorization: Bearer " + token);
            }
        };
        RunStateRepository states = new RunStateRepository();
        assertEquals(RunStatus.ESCALATED, executor(client, states).execute(timeout(0), RETRY).status());
        var outcome = states.find(KEY).orElseThrow().outcomes().get(0);
        assertFalse(outcome.summary().contains(token));
        assertFalse(assertInstanceOf(Action.Escalate.class, outcome.action()).message().contains(token));
    }

    @Test
    void repairPreparationFailureProducesEscalation() {
        RunStateRepository states = new RunStateRepository();
        var executor = new GuardedActionExecutor(new StubActionsClient(), states,
                Map.of("java_format", new JavaFormatFixer()), new JavacFixValidator(),
                (r, b, h, t, d, f) -> fail("Must not open a PR"),
                () -> { throw new IllegalStateException("Could not read candidate files"); },
                "main", 2, seconds -> {});
        var outcome = assertDoesNotThrow(() -> executor.execute(timeout(0), REPAIR));
        assertEquals(RunStatus.ESCALATED, outcome.status());
        assertEquals(RunStatus.ESCALATED, states.find(KEY).orElseThrow().status());
    }
    @Test
    void staleEventWaitsForAttemptAfterLiveAttempt() {
        var client = new StubActionsClient();
        client.snapshot = new RunAttemptStatus(2, "completed", "failure");
        var executor = executor(client, new RunStateRepository());
        assertEquals(RunStatus.RETRY_REQUESTED, executor.execute(timeout(0), RETRY).status());
        assertEquals(1, client.reruns.get());
        assertEquals(RunStatus.RETRY_REQUESTED, executor.verifyFollowUp(KEY).status());
        client.snapshot = new RunAttemptStatus(3, "completed", "success");
        assertEquals(RunStatus.RESOLVED, executor.verifyFollowUp(KEY).status());
    }

    @Test
    void pendingRunDoesNotBlockAnotherRunDuringSleep() throws Exception {
        var sleeping = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var client = new StubActionsClient() {
            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return runId.equals("42") ? new RunAttemptStatus(2, "in_progress", "in_progress")
                        : new RunAttemptStatus(2, "completed", "success");
            }
        };
        var executor = new GuardedActionExecutor(client, new RunStateRepository(), Map.of(),
                new JavacFixValidator(), (r, b, h, t, d, f) -> fail("No repair expected"),
                Map::of, "main", 2, seconds -> {
                    sleeping.countDown();
                    release.await();
                });
        var workers = Executors.newFixedThreadPool(2);
        try {
            var pending = workers.submit(() -> executor.verifyFollowUp(KEY, 2, 1));
            assertTrue(sleeping.await(2, TimeUnit.SECONDS));
            var other = workers.submit(() -> executor.verifyFollowUp(new RunKey(KEY.repository(), "43")));
            assertEquals(RunStatus.RESOLVED, other.get(2, TimeUnit.SECONDS).status());
            assertFalse(pending.isDone());
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }
}
