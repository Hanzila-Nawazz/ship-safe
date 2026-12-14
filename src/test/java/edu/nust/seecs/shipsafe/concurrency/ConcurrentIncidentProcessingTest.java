package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunState;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrentIncidentProcessingTest {

    private static final RuleEngine TEST_ENGINE = event -> switch (event.kind()) {
        case "network_timeout" -> event.attempts() < 2
                ? new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "Transient timeout")
                : new Decision("DEFAULT", new Action.Escalate("Retry limit reached"), "Exhausted retries");
        case "format_violation" -> new Decision(
                "JAVA_FORMAT_VIOLATION",
                new Action.ProposeFix("java_format"),
                "Formatting mismatch");
        default -> new Decision("DEFAULT", new Action.Escalate("Unknown failure"), "Escalate to developer");
    };

    @Test
    void processesDistinctRunsConcurrentlyWithoutLoss() throws InterruptedException {
        FailureEventQueue queue = new FailureEventQueue();
        RunStateRepository repository = new RunStateRepository();
        AtomicInteger executions = new AtomicInteger(0);

        ActionHandler handler = (event, decision) -> {
            executions.incrementAndGet();
            RunStatus status = decision.action() instanceof Action.Retry
                    ? RunStatus.RETRY_REQUESTED
                    : RunStatus.ESCALATED;
            return new ActionOutcome(
                    new RunKey(event.repository(), event.runId()),
                    decision.ruleName(),
                    decision.action(),
                    status,
                    decision.reason(),
                    Instant.now());
        };

        try (IncidentWorkerPool pool = new IncidentWorkerPool(4, queue, TEST_ENGINE, repository, handler)) {
            pool.start();
            for (int i = 0; i < 20; i++) {
                FailureEvent event = new FailureEvent(
                        "owner/repo",
                        "run-" + i,
                        "job-" + i,
                        "network_timeout",
                        "build",
                        0,
                        false,
                        "timed out");
                assertTrue(queue.offer(event));
            }
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));
            assertEquals(20, executions.get());
            assertEquals(20, pool.processedCount());
            assertEquals(0, pool.duplicateSkippedCount());
            assertEquals(0, pool.errorCount());
            assertEquals(20, repository.size());
        }
    }

    @Test
    void suppressesDuplicateSimultaneousEventsForSameRun() throws InterruptedException {
        FailureEventQueue queue = new FailureEventQueue();
        RunStateRepository repository = new RunStateRepository();
        AtomicInteger executions = new AtomicInteger(0);

        ActionHandler handler = (event, decision) -> {
            executions.incrementAndGet();
            return new ActionOutcome(
                    new RunKey(event.repository(), event.runId()),
                    decision.ruleName(),
                    decision.action(),
                    RunStatus.RETRY_REQUESTED,
                    "Retried once",
                    Instant.now());
        };

        try (IncidentWorkerPool pool = new IncidentWorkerPool(4, queue, TEST_ENGINE, repository, handler)) {
            pool.start();
            int producers = 12;
            CountDownLatch ready = new CountDownLatch(producers);
            CountDownLatch go = new CountDownLatch(1);
            ExecutorService producerPool = Executors.newFixedThreadPool(producers);
            for (int i = 0; i < producers; i++) {
                producerPool.submit(() -> {
                    ready.countDown();
                    try {
                        go.await();
                        queue.offer(new FailureEvent(
                                "owner/repo",
                                "run-777",
                                "compile-job",
                                "network_timeout",
                                "build",
                                0,
                                false,
                                "connection reset"));
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            producerPool.shutdown();
            assertTrue(producerPool.awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));

            assertEquals(1, executions.get());
            assertEquals(1, pool.processedCount());
            assertEquals(producers - 1, pool.duplicateSkippedCount());
            RunState state = repository.find(new RunKey("owner/repo", "run-777")).orElseThrow();
            assertEquals(RunStatus.RETRY_REQUESTED, state.status());
            assertEquals(1, state.outcomes().size());
        }
    }

    @Test
    void mixedConcurrentStressPreservesAtMostOnceActionPerRun() throws InterruptedException {
        FailureEventQueue queue = new FailureEventQueue(512);
        RunStateRepository repository = new RunStateRepository();
        Map<String, AtomicInteger> perRunCounts = new ConcurrentHashMap<>();

        ActionHandler handler = (event, decision) -> {
            perRunCounts.computeIfAbsent(event.runId(), k -> new AtomicInteger()).incrementAndGet();
            return new ActionOutcome(
                    new RunKey(event.repository(), event.runId()),
                    decision.ruleName(),
                    decision.action(),
                    RunStatus.REPAIR_PROPOSED,
                    "Proposed format fix",
                    Instant.now());
        };

        try (IncidentWorkerPool pool = new IncidentWorkerPool(6, queue, TEST_ENGINE, repository, handler)) {
            pool.start();
            int distinctRuns = 15;
            int copiesPerRun = 5;
            for (int copy = 0; copy < copiesPerRun; copy++) {
                for (int run = 0; run < distinctRuns; run++) {
                    assertTrue(queue.offer(new FailureEvent(
                            "owner/repo",
                            "run-" + run,
                            "format-job",
                            "format_violation",
                            "build",
                            0,
                            false,
                            "spotless check failed")));
                }
            }
            assertTrue(pool.stopAndAwait(5, TimeUnit.SECONDS));
            assertEquals(distinctRuns, pool.processedCount());
            assertEquals(distinctRuns * (copiesPerRun - 1), pool.duplicateSkippedCount());
            assertEquals(0, pool.errorCount());
            for (int run = 0; run < distinctRuns; run++) {
                assertEquals(1, perRunCounts.get("run-" + run).get());
            }
        }
    }
}
