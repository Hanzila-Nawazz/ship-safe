package edu.nust.seecs.shipsafe.execution;

/**
 * Validates a {@link FixProposal} (e.g., by compiling or running checks)
 * before ShipSafe is allowed to open a repair pull request.
 */
@FunctionalInterface
public interface FixValidator {

    /**
     * Result of validating a candidate repair.
     *
     * @param passed {@code true} if validation succeeded
     * @param message diagnostic summary
     */
    record ValidationResult(boolean passed, String message) {
    }

    /**
     * Validates the proposed file edits.
     *
     * @param proposal non-null fix proposal
     * @return non-null {@link ValidationResult}
     * @implNote Precondition: proposal describes candidate edits. Postcondition: returns validation result without modifying the repository.
     */
    ValidationResult validate(FixProposal proposal);
}
