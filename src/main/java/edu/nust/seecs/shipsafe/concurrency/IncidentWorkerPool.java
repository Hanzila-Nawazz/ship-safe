package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;

import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Multi-worker incident processor that drains a {@link FailureEventQueue},
 * evaluates each event with {@link RuleEngine}, and coordinates through
 * {@link RunStateRepository#claim(RunKey, String)} so duplicate or simultaneous
 * events for the same run never execute the same action twice.
 *
 * <p>Thread safety:
 * <ul>
 *   <li>Queue handoff uses {@link FailureEventQueue} backed by {@code LinkedBlockingQueue}.</li>
 *   <li>Per-run state and action claims are protected by {@link RunStateRepository}'s monitor lock.</li>
 *   <li>Worker counters use lock-free {@link AtomicInteger} and {@link AtomicBoolean} flags.</li>
 * </ul>
 */
public final class IncidentWorkerPool implements AutoCloseable {

    private static final ThreadLocal<String> ACTIVE_WORKER_CLAIM = new ThreadLocal<>();

    private final FailureEventQueue queue;
    private final RuleEngine ruleEngine;
    private final RunStateRepository repository;
    private final ActionHandler actionHandler;
    private final ExecutorService executor;
    private final int workerCount;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger processedCount = new AtomicInteger(0);
    private final AtomicInteger duplicateSkippedCount = new AtomicInteger(0);
    private final AtomicInteger errorCount = new AtomicInteger(0);

    /**
     * Creates a worker pool wired to the shared queue, rule engine, repository, and action handler.
     *
     * @param workerCount number of concurrent worker threads; must be positive
     * @param queue shared thread-safe event queue
     * @param ruleEngine policy evaluator
     * @param repository synchronized run-state repository
     * @param actionHandler handler invoked at most once per claimed {@code (runKey, actionKey)}
     * @throws IllegalArgumentException if {@code workerCount <= 0} or any dependency is null
     * @implNote Precondition: positive worker count and non-null dependencies. Postcondition: initialized pool with zero counters and no running tasks.
     */
    public IncidentWorkerPool(
            int workerCount,
            FailureEventQueue queue,
            RuleEngine ruleEngine,
            RunStateRepository repository,
            ActionHandler actionHandler) {
        if (workerCount <= 0) {
            throw new IllegalArgumentException("workerCount must be positive");
        }
        if (queue == null || ruleEngine == null || repository == null || actionHandler == null) {
            throw new IllegalArgumentException("queue, ruleEngine, repository, and actionHandler must not be null");
        }
        this.workerCount = workerCount;
        this.queue = queue;
        this.ruleEngine = ruleEngine;
        this.repository = repository;
        this.actionHandler = actionHandler;
        AtomicInteger threadIds = new AtomicInteger(1);
        this.executor = Executors.newFixedThreadPool(workerCount, runnable -> {
            Thread thread = new Thread(runnable, "shipsafe-worker-" + threadIds.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Starts the worker threads if not already started.
     *
     * @implNote Precondition: pool has not been closed. Postcondition: {@code workerCount}
     * workers are polling the shared queue.
     */
    public void start() {
        if (running.compareAndSet(false, true)) {
            for (int i = 0; i < workerCount; i++) {
                executor.submit(this::runWorkerLoop);
            }
        }
    }

    /**
     * Stops accepting new loop iterations, drains remaining queued events, and awaits termination.
     *
     * @param timeout maximum wait duration
     * @param unit time unit for {@code timeout}
     * @return {@code true} if all workers terminated cleanly within the timeout
     * @throws InterruptedException if interrupted while awaiting termination
     * @throws NullPointerException if unit is null
     * @implNote Precondition: unit is non-null and producers have finished. Postcondition: termination is requested and result reports whether it completed.
     */
    public boolean stopAndAwait(long timeout, TimeUnit unit) throws InterruptedException {
        running.set(false);
        executor.shutdown();
        return executor.awaitTermination(timeout, unit);
    }

    /**
     * Requests immediate worker shutdown.
     *
     * @implNote Precondition: none. Postcondition: running is false and executor shutdown is requested.
     */
    @Override
    public void close() {
        running.set(false);
        executor.shutdownNow();
    }

    /**
     * Returns the number of events whose action was claimed and handled.
     *
     * @return non-negative count
     * @implNote Precondition: none. Postcondition: returns a monotonic count of handled events.
     */
    public int processedCount() {
        return processedCount.get();
    }

    /**
     * Returns the number of duplicate events skipped because the action was already claimed.
     *
     * @return non-negative count
     * @implNote Precondition: none. Postcondition: returns the duplicate count at observation.
     */
    public int duplicateSkippedCount() {
        return duplicateSkippedCount.get();
    }

    /**
     * Returns the number of events that encountered an unexpected exception during handling.
     *
     * @return non-negative count
     * @implNote Precondition: none. Postcondition: returns the error count at observation.
     */
    public int errorCount() {
        return errorCount.get();
    }

    /**
     * Derives the idempotency claim key for a failure event and its policy decision.
     *
     * @param event failure event
     * @param decision policy decision
     * @return non-blank claim key
     * @throws NullPointerException if decision is null or event is null for retry
     * @implNote Precondition: event and decision are non-null. Postcondition: returns the action identity for deduplication.
     */
    public static String actionKeyFor(FailureEvent event, Decision decision) {
        Action action = decision.action();
        if (action instanceof Action.Retry) {
            return "retry:attempt-" + event.attempts();
        }
        if (action instanceof Action.ProposeFix fix) {
            return "propose_fix:" + fix.fixerName();
        }
        if (action instanceof Action.Suggest) {
            return "suggest:" + decision.ruleName();
        }
        return "escalate:" + decision.ruleName();
    }

    /**
     * Returns whether the current worker thread already holds the claim for {@code (runKey, actionKey)}.
     *
     * @param runKey run identifier
     * @param actionKey action claim key
     * @return {@code true} if the current thread acquired this claim in {@link #processSingle}
     * @implNote Precondition: none. Postcondition: reports whether this worker owns the matching claim.
     */
    public static boolean holdsActiveClaim(RunKey runKey, String actionKey) {
        if (runKey == null || actionKey == null) {
            return false;
        }
        String expected = runKey.repository() + "|" + runKey.runId() + "|" + actionKey.strip();
        return expected.equals(ACTIVE_WORKER_CLAIM.get());
    }

    private void runWorkerLoop() {
        while (running.get() || !queue.isEmpty()) {
            try {
                FailureEvent event = queue.poll(25, TimeUnit.MILLISECONDS);
                if (event == null) {
                    continue;
                }
                processSingle(event);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void processSingle(FailureEvent event) {
        RunKey runKey = new RunKey(event.repository(), event.runId());
        try {
            repository.markObserved(runKey);
            Decision decision = ruleEngine.evaluate(event);
            String actionKey = actionKeyFor(event, decision);
            if (!repository.claim(runKey, actionKey)) {
                duplicateSkippedCount.incrementAndGet();
                return;
            }
            ACTIVE_WORKER_CLAIM.set(runKey.repository() + "|" + runKey.runId() + "|" + actionKey.strip());
            ActionOutcome outcome;
            try {
                outcome = actionHandler.handle(event, decision);
            } finally {
                ACTIVE_WORKER_CLAIM.remove();
            }
            if (outcome == null) {
                throw new IllegalStateException("actionHandler returned null outcome");
            }
            repository.record(outcome);
            processedCount.incrementAndGet();
        } catch (RuntimeException | AssertionError ex) {
            errorCount.incrementAndGet();
            repository.record(new ActionOutcome(
                    runKey,
                    "WORKER_ERROR",
                    new Action.Escalate("Worker processing failed safely: " + ex.getMessage()),
                    RunStatus.ESCALATED,
                    "Worker error escalated safely: " + ex.getMessage(),
                    Instant.now()));
        }
    }
}
