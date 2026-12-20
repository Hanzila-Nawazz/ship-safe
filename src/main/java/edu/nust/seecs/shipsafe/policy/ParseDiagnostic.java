package edu.nust.seecs.shipsafe.policy;

/**
 * One user-facing DSL problem at a one-based source location.
 *
 * @param line one-based line number
 * @param column one-based column number
 * @param message description of the problem
 */
public record ParseDiagnostic(int line, int column, String message) {

    /**
     * Validates a diagnostic before it is shown to a user.
     *
     * @param line one-based line number
     * @param column one-based column number
     * @param message description of the problem
     * @throws IllegalArgumentException if location or message is invalid
     * @implNote Precondition: none. Postcondition: the diagnostic is an immutable valid value.
     */
    public ParseDiagnostic {
        if (line < 1 || column < 1 || message == null || message.isBlank()) {
            throw new IllegalArgumentException("diagnostic needs a location and message");
        }
    }
}
