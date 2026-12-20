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
     * @throws IllegalArgumentException for null event or decision
     * @implNote Precondition: event and decision are non-null. Postcondition: executes a claimed permissible action or returns an escalation; duplicates leave recorded status intact.
     */
    ActionOutcome execute(FailureEvent event, Decision decision);
}
