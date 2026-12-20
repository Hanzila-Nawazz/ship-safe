package edu.nust.seecs.shipsafe.execution;

import java.util.Map;

/**
 * Immutable candidate repair produced by an {@link AllowlistedFixer}.
 *
 * @param fixerName allowlisted fixer name
 * @param summary concise description of the deterministic edits
 * @param updatedFiles unmodifiable map of relative path to updated file content
 */
public record FixProposal(
        String fixerName,
        String summary,
        Map<String, String> updatedFiles) {

    /**
     * Validates and defensively copies the proposed file map.
     *
     * @param fixerName allowlisted fixer name
     * @param summary concise description of the deterministic edits
     * @param updatedFiles unmodifiable map of relative path to updated file content
     * @throws IllegalArgumentException if required fields are blank or null
     * @throws NullPointerException if file map contains null keys or values
     * @implNote Precondition: non-blank name and summary, non-null file map. Postcondition: immutable file map.
     */
    public FixProposal {
        if (fixerName == null || fixerName.isBlank()) {
            throw new IllegalArgumentException("fixerName must not be blank");
        }
        if (summary == null || summary.isBlank()) {
            throw new IllegalArgumentException("summary must not be blank");
        }
        if (updatedFiles == null) {
            throw new IllegalArgumentException("updatedFiles must not be null");
        }
        fixerName = fixerName.strip();
        summary = summary.strip();
        updatedFiles = Map.copyOf(updatedFiles);
    }
}
