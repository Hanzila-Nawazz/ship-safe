package edu.nust.seecs.shipsafe.concurrency;

import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.state.ActionOutcome;

/**
 * Executes or records a claimed policy decision for a failure event.
 */
@FunctionalInterface
public interface ActionHandler {

    /**
     * Handles a claimed decision for {@code event}.
     *
     * @param event non-null failure event
     * @param decision non-null policy decision
     * @return non-null {@link ActionOutcome} to record in the run-state repository
     */
    ActionOutcome handle(FailureEvent event, Decision decision);
}
