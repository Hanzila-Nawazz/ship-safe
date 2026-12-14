package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.state.ActionOutcome;

/**
 * Carries out only permitted policy decisions without bypassing safety boundaries.
 */
public interface ActionExecutor {

    /**
     * Executes or escalates a policy {@link Decision} for {@code event}.
     *
     * @param event non-null normalized failure event
     * @param decision non-null policy decision
     * @return non-null {@link ActionOutcome} audit record
     */
    ActionOutcome execute(FailureEvent event, Decision decision);
}
