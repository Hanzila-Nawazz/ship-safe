package edu.nust.seecs.shipsafe.core;

import java.io.IOException;

/**
 * Converts one failed workflow job or saved fixture into a normalized event.
 * The GitHub adapter and the offline fixture adapter will implement this boundary.
 */
@FunctionalInterface
public interface FailureSource {

    /**
     * Loads and normalizes one failure without deciding or executing an action.
     *
     * @param repository owner/name repository or offline fixture name
     * @param runId workflow run identifier or synthetic fixture identifier
     * @param jobId failed job identifier or synthetic fixture identifier
     * @return immutable event with sanitized evidence and non-negative attempts
     * @throws IOException if the source cannot be read or the failure cannot be normalized
     * @implNote Precondition: identifiers refer to the requested source and are non-blank.
     * Postcondition: the result is a valid FailureEvent; no repair or retry occurs.
     */
    FailureEvent load(String repository, String runId, String jobId) throws IOException;
}
