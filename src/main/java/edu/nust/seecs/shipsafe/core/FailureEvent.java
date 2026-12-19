package edu.nust.seecs.shipsafe.core;

/**
 * A normalized failure passed from an input adapter to the policy engine.
 * The four DSL fields are {@code kind}, {@code stage}, {@code attempts}, and
 * {@code knownFlaky}. The other fields identify the run and carry safe evidence.
 *
 * <p>This is the B2 handoff shape. B3 will add stronger validation, evidence
 * limits, and secret masking at the ingestion boundary.
 *
 * @param repository GitHub repository in owner/name form, or a fixture name
 * @param runId workflow run identifier, including a synthetic fixture identifier
 * @param jobId failed job identifier, including a synthetic fixture identifier
 * @param kind normalized failure category; unknown values remain possible
 * @param stage pipeline stage such as build, test, security, or deploy
 * @param attempts number of prior retries, never negative
 * @param knownFlaky whether the failed test is explicitly known to be flaky
 * @param evidence sanitized explanation or bounded log excerpt
 */
public record FailureEvent(
        String repository,
        String runId,
        String jobId,
        String kind,
        String stage,
        int attempts,
        boolean knownFlaky,
        String evidence) {

    /**
     * Rejects missing identity or DSL fields and negative retry counts.
     *
     * @param repository GitHub repository in owner/name form, or a fixture name
     * @param runId workflow run identifier, including a synthetic fixture identifier
     * @param jobId failed job identifier, including a synthetic fixture identifier
     * @param kind normalized failure category; unknown values remain possible
     * @param stage pipeline stage such as build, test, security, or deploy
     * @param attempts number of prior retries, never negative
     * @param knownFlaky whether the failed test is explicitly known to be flaky
     * @param evidence sanitized explanation or bounded log excerpt
     * @throws IllegalArgumentException if a required field is blank or attempts is negative
     * @implNote Precondition: evidence has already been sanitized by the input adapter.
     * Postcondition: every text component is non-null and identity/DSL fields are non-blank.
     */
    public FailureEvent {
        requireText(repository, "repository");
        requireText(runId, "runId");
        requireText(jobId, "jobId");
        requireText(kind, "kind");
        requireText(stage, "stage");
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts must not be negative");
        }
        if (evidence == null) {
            throw new IllegalArgumentException("evidence must not be null");
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
