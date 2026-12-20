package edu.nust.seecs.shipsafe.state;

/**
 * Lifecycle states tracked for a workflow run in {@link RunStateRepository}.
 */
public enum RunStatus {
    /** Run has entered the repository. */
    OBSERVED,
    /** A worker holds an action claim. */
    ACTION_CLAIMED,
    /** GitHub accepted a bounded rerun request. */
    RETRY_REQUESTED,
    /** A validated repair PR is awaiting review. */
    REPAIR_PROPOSED,
    /** The observed follow-up succeeded. */
    RESOLVED,
    /** Developer intervention was requested. */
    ESCALATED
}
