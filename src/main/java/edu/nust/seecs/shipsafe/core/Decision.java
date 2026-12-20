package edu.nust.seecs.shipsafe.core;

/**
 * An immutable policy result. The executor receives this value after rule evaluation.
 * A rule name of {@code DEFAULT} identifies a controlled fallback escalation.
 *
 * @param ruleName matched DSL rule name, or DEFAULT when none matches
 * @param action typed requested action; constructing a decision has no side effect
 * @param reason brief evidence-based explanation for the chosen action
 */
public record Decision(String ruleName, Action action, String reason) {

    /**
     * Rejects incomplete decisions before an executor can receive them.
     *
     * @param ruleName matched DSL rule name, or DEFAULT when none matches
     * @param action typed requested action; constructing a decision has no side effect
     * @param reason brief evidence-based explanation for the chosen action
     * @throws IllegalArgumentException if a required field is missing or blank
     * @implNote Precondition: reason contains no secret values. Postcondition:
     * all components are non-null and the text components are non-blank.
     */
    public Decision {
        if (ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("ruleName must not be blank");
        }
        if (action == null) {
            throw new IllegalArgumentException("action must not be null");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
    }
}
