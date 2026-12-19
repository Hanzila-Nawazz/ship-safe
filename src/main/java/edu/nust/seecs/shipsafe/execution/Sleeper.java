package edu.nust.seecs.shipsafe.execution;

/**
 * Pause strategy used for bounded retry delays and follow-up polling.
 */
@FunctionalInterface
public interface Sleeper {

    /**
     * Pauses execution for {@code seconds} seconds.
     *
     * @param seconds non-negative delay in seconds
     * @throws InterruptedException if the thread is interrupted while waiting
     * @implNote Precondition: delay is non-negative. Postcondition: delay strategy has completed.
     */
    void sleepSeconds(int seconds) throws InterruptedException;
}
