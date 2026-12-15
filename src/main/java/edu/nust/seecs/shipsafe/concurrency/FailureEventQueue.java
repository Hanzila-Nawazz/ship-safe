package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Thread-safe bounded queue of normalized {@link FailureEvent} items shared
 * between producers and worker threads.
 */
public final class FailureEventQueue {

    /** Default maximum capacity for queued failure events. */
    public static final int DEFAULT_CAPACITY = 256;

    private final BlockingQueue<FailureEvent> queue;

    /**
     * Creates a queue with {@link #DEFAULT_CAPACITY}.
     */
    public FailureEventQueue() {
        this(DEFAULT_CAPACITY);
    }

    /**
     * Creates a bounded queue with the given positive capacity.
     *
     * @param capacity maximum number of queued events; must be positive
     * @throws IllegalArgumentException if {@code capacity <= 0}
     */
    public FailureEventQueue(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.queue = new LinkedBlockingQueue<>(capacity);
    }

    /**
     * Enqueues an event if space is immediately available.
     *
     * @param event non-null failure event
     * @return {@code true} if accepted; {@code false} if the queue is full
     * @throws IllegalArgumentException if {@code event} is null
     */
    public boolean offer(FailureEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        return queue.offer(event);
    }

    /**
     * Inserts an event, waiting up to the given timeout if the queue is full.
     *
     * @param event non-null failure event
     * @param timeout maximum wait time
     * @param unit time unit for {@code timeout}
     * @return {@code true} if accepted; {@code false} on timeout
     * @throws InterruptedException if interrupted while waiting
     * @throws IllegalArgumentException if {@code event} or {@code unit} is null
     */
    public boolean put(FailureEvent event, long timeout, TimeUnit unit) throws InterruptedException {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (unit == null) {
            throw new IllegalArgumentException("unit must not be null");
        }
        return queue.offer(event, timeout, unit);
    }

    /**
     * Retrieves and removes the head of the queue, waiting up to {@code timeout} if empty.
     *
     * @param timeout maximum wait time
     * @param unit time unit for {@code timeout}
     * @return next {@link FailureEvent}, or {@code null} if the timeout elapsed
     * @throws InterruptedException if interrupted while waiting
     */
    public FailureEvent poll(long timeout, TimeUnit unit) throws InterruptedException {
        if (unit == null) {
            throw new IllegalArgumentException("unit must not be null");
        }
        return queue.poll(timeout, unit);
    }

    /**
     * Returns the current number of queued events.
     *
     * @return non-negative queue size
     */
    public int size() {
        return queue.size();
    }

    /**
     * Returns whether the queue currently has no events.
     *
     * @return {@code true} if empty
     */
    public boolean isEmpty() {
        return queue.isEmpty();
    }
}
