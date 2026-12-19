package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkerRegressionTest {

    @Test
    void workerErrorDoesNotExposeCredentialInStoredAction() throws Exception {
        String secret = "ghp_synthetic1234567890";
        var queue = new FailureEventQueue();
        var states = new RunStateRepository();
        var event = new FailureEvent("fixture", "1", "build", "unknown", "build", 0, false, "error");
        var decision = new Decision("DEFAULT", new Action.Escalate("Investigate"), "unknown failure");
        try (var pool = new IncidentWorkerPool(1, queue, ignored -> decision, states, (e, d) -> {
            throw new IllegalStateException("Authorization: Bearer " + secret);
        })) {
            pool.start();
            assertTrue(queue.offer(event));
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));
            assertEquals(1, pool.errorCount());
        }
        var outcome = states.find(new RunKey("fixture", "1")).orElseThrow().outcomes().get(0);
        assertFalse(outcome.summary().contains(secret));
        assertFalse(assertInstanceOf(Action.Escalate.class, outcome.action()).message().contains(secret));
    }

    @Test
    void assertionFailureDoesNotKillWorker() throws Exception {
        var queue = new FailureEventQueue();
        var states = new RunStateRepository();
        var decision = new Decision("DEFAULT", new Action.Escalate("Investigate"), "unknown");
        try (var pool = new IncidentWorkerPool(1, queue, event -> {
            if (event.runId().equals("1")) throw new AssertionError("engine invariant");
            return decision;
        }, states, (event, ignored) -> {
            if (event.runId().equals("2")) throw new AssertionError("handler invariant");
            return new edu.nust.seecs.shipsafe.state.ActionOutcome(new RunKey("fixture", event.runId()),
                    "DEFAULT", decision.action(), edu.nust.seecs.shipsafe.state.RunStatus.ESCALATED,
                    "handled", java.time.Instant.now());
        })) {
            pool.start();
            for (int i = 1; i <= 3; i++) {
                assertTrue(queue.offer(new FailureEvent("fixture", "" + i, "build", "unknown", "build", 0, false, "error")));
            }
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));
            assertEquals(2, pool.errorCount());
            assertEquals(1, pool.processedCount());
            assertTrue(queue.isEmpty());
            assertEquals(3, states.size());
        }
    }

}
