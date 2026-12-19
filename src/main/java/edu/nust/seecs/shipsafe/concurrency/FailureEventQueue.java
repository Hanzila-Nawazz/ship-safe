package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Thread-safe bounded queue of normalized {@link FailureEvent} items shared
 * between producers and worker threads.
 *
 * <p>AF: queue iteration order represents pending events in FIFO order.
 * RI: queue is non-null, bounded by its positive construction capacity, and
 * contains only non-null immutable events. LinkedBlockingQueue maintains the
 * element and capacity invariants atomically.
 */
public final class FailureEventQueue {

    /** Default maximum capacity for queued failure events. */
    public static final int DEFAULT_CAPACITY = 256;

    private final BlockingQueue<FailureEvent> queue;
    private final int capacity;

    /**
     * Creates a queue with {@link #DEFAULT_CAPACITY}.
     * @implNote Precondition: none. Postcondition: empty queue of default capacity.
     */
    public FailureEventQueue() {
        this(DEFAULT_CAPACITY);
    }

    /**
     * Creates a bounded queue with the given positive capacity.
     *
     * @param capacity maximum number of queued events; must be positive
     * @throws IllegalArgumentException if {@code capacity <= 0}
     * @implNote Precondition: positive capacity. Postcondition: empty queue of that capacity.
     */
    public FailureEventQueue(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        this.queue = new LinkedBlockingQueue<>(capacity);
        assert checkRep();
    }

    /**
     * Enqueues an event if space is immediately available.
     *
     * @param event non-null failure event
     * @return {@code true} if accepted; {@code false} if the queue is full
     * @throws IllegalArgumentException if {@code event} is null
     * @implNote Precondition: event is non-null. Postcondition: successful insertion adds event at the tail.
     */
    public boolean offer(FailureEvent event) {
        assert checkRep();
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        boolean result = queue.offer(event);
        assert checkRep();
        return result;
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
     * @implNote Precondition: event and unit are non-null. Postcondition: successful insertion adds event at the tail.
     */
    public boolean put(FailureEvent event, long timeout, TimeUnit unit) throws InterruptedException {
        assert checkRep();
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (unit == null) {
            throw new IllegalArgumentException("unit must not be null");
        }
        boolean result = queue.offer(event, timeout, unit);
        assert checkRep();
        return result;
    }

    /**
     * Retrieves and removes the head of the queue, waiting up to {@code timeout} if empty.
     *
     * @param timeout maximum wait time
     * @param unit time unit for {@code timeout}
     * @return next {@link FailureEvent}, or {@code null} if the timeout elapsed
     * @throws InterruptedException if interrupted while waiting
     * @throws IllegalArgumentException if unit is null
     * @implNote Precondition: unit is non-null. Postcondition: removes and returns the head if available.
     */
    public FailureEvent poll(long timeout, TimeUnit unit) throws InterruptedException {
        assert checkRep();
        if (unit == null) {
            throw new IllegalArgumentException("unit must not be null");
        }
        FailureEvent result = queue.poll(timeout, unit);
        assert checkRep();
        return result;
    }

    /**
     * Returns the current number of queued events.
     *
     * @return non-negative queue size
     * @implNote Precondition: none. Postcondition: returns size at one instant without modifying the queue.
     */
    public int size() {
        assert checkRep();
        int result = queue.size();
        assert checkRep();
        return result;
    }

    /**
     * Returns whether the queue currently has no events.
     *
     * @return {@code true} if empty
     * @implNote Precondition: none. Postcondition: reports whether queue was empty at one instant.
     */
    public boolean isEmpty() {
        assert checkRep();
        boolean result = queue.isEmpty();
        assert checkRep();
        return result;
    }
    private boolean checkRep() {
        return queue != null && capacity > 0 && queue.size() <= capacity;
    }
}
