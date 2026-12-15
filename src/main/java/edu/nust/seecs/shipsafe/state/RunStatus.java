package edu.nust.seecs.shipsafe.state;

/**
 * Lifecycle states tracked for a workflow run in {@link RunStateRepository}.
 */
public enum RunStatus {
    OBSERVED,
    ACTION_CLAIMED,
    RETRY_REQUESTED,
    REPAIR_PROPOSED,
    RESOLVED,
    ESCALATED
}
