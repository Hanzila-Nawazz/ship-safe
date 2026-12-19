package edu.nust.seecs.shipsafe.state;

/**
 * Immutable identifier for a workflow run within a repository.
 *
 * @param repository repository in {@code owner/name} form or fixture name
 * @param runId workflow run identifier
 */
public record RunKey(String repository, String runId) {

    /**
     * Validates and trims the repository and run identifiers.
     *
     * @param repository repository in {@code owner/name} form or fixture name
     * @param runId workflow run identifier
     * @throws IllegalArgumentException if either component is null or blank
     * @implNote Precondition: both components are non-blank.
     * Postcondition: both stored components are non-blank and trimmed.
     */
    public RunKey {
        if (repository == null || repository.isBlank()) {
            throw new IllegalArgumentException("repository must not be blank");
        }
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        repository = repository.strip();
        runId = runId.strip();
    }
}
