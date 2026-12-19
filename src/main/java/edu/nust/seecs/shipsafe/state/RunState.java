package edu.nust.seecs.shipsafe.state;

import java.util.List;
import java.util.Set;

/**
 * Immutable snapshot of a workflow run's current status, claimed action keys,
 * and recorded outcomes.
 *
 * @param runKey non-null run identifier
 * @param status non-null current status
 * @param claimedActionKeys unmodifiable set of claimed action keys
 * @param outcomes unmodifiable list of recorded outcomes in chronological order
 */
public record RunState(
        RunKey runKey,
        RunStatus status,
        Set<String> claimedActionKeys,
        List<ActionOutcome> outcomes) {

    /**
     * Creates an immutable snapshot with defensive copies of all collections.
     *
     * @param runKey non-null run identifier
     * @param status non-null current status
     * @param claimedActionKeys unmodifiable set of claimed action keys
     * @param outcomes unmodifiable list of recorded outcomes in chronological order
     * @throws IllegalArgumentException if any component is null or contains nulls
     * @implNote Precondition: {@code claimedActionKeys} and {@code outcomes} contain no nulls.
     * Postcondition: returned collections are unmodifiable and isolated from caller mutation.
     */
    public RunState {
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        if (status == null) {
            throw new IllegalArgumentException("status must not be null");
        }
        if (claimedActionKeys == null || outcomes == null) {
            throw new IllegalArgumentException("collections must not be null");
        }
        try {
            claimedActionKeys = Set.copyOf(claimedActionKeys);
            outcomes = List.copyOf(outcomes);
        } catch (NullPointerException ex) {
            throw new IllegalArgumentException("collections must not contain null elements", ex);
        }
    }
}
