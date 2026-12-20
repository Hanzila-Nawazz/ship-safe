package edu.nust.seecs.shipsafe.state;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.telemetry.EvidenceSanitizer;

import java.time.Instant;

/**
 * Immutable audit record of an action or escalation recorded for a workflow run.
 *
 * @param runKey non-null run identifier
 * @param ruleName non-blank matched DSL rule name or {@code DEFAULT}
 * @param action non-null typed action associated with this outcome
 * @param status non-null resulting run status
 * @param summary non-blank sanitized explanation of what occurred
 * @param recordedAt non-null timestamp when the outcome was recorded
 */
public record ActionOutcome(
        RunKey runKey,
        String ruleName,
        Action action,
        RunStatus status,
        String summary,
        Instant recordedAt) {

    /**
     * Validates all fields and sanitizes summary and escalation text.
     *
     * @param runKey non-null run identifier
     * @param ruleName non-blank matched DSL rule name or {@code DEFAULT}
     * @param action non-null typed action associated with this outcome
     * @param status non-null resulting run status
     * @param summary non-blank sanitized explanation of what occurred
     * @param recordedAt non-null timestamp when the outcome was recorded
     * @throws IllegalArgumentException if any required field is missing or blank
     * @implNote Precondition: all parameters are non-null and {@code ruleName}/{@code summary}
     * contain visible text. Postcondition: summary and any escalation message are sanitized and bounded.
     */
    public ActionOutcome {
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        if (ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("ruleName must not be blank");
        }
        if (action == null) {
            throw new IllegalArgumentException("action must not be null");
        }
        if (status == null) {
            throw new IllegalArgumentException("status must not be null");
        }
        String sanitized = EvidenceSanitizer.sanitize(summary);
        if (sanitized.isBlank()) {
            throw new IllegalArgumentException("summary must not be blank");
        }
        if (recordedAt == null) {
            throw new IllegalArgumentException("recordedAt must not be null");
        }
        if (action instanceof Action.Escalate escalation) {
            String message = EvidenceSanitizer.sanitize(escalation.message());
            action = new Action.Escalate(message.isBlank() ? "Escalated" : message);
        }
        ruleName = ruleName.strip();
        summary = sanitized;
    }
}
