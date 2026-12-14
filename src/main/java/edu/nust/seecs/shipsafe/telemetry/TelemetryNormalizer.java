package edu.nust.seecs.shipsafe.telemetry;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.Locale;

/**
 * Normalizes raw telemetry inputs into a validated, sanitized {@link FailureEvent}.
 *
 * <p>Identity fields are trimmed and checked, DSL fields ({@code kind}, {@code stage})
 * are normalized to lowercase tokens, and evidence is sanitized and bounded before
 * constructing the immutable {@link FailureEvent}.
 */
public final class TelemetryNormalizer {

    private TelemetryNormalizer() {
    }

    /**
     * Builds a normalized {@link FailureEvent} from raw adapter fields and a {@link LogExcerpt}.
     *
     * @param repository repository in {@code owner/name} form or fixture identifier
     * @param runId workflow run identifier
     * @param jobId failed job identifier
     * @param kind raw failure kind; blank values normalize to {@code "unknown"}
     * @param stage raw pipeline stage; blank values normalize to {@code "unknown"}
     * @param attempts prior retry attempts; must be non-negative
     * @param knownFlaky whether the failure is known to be flaky
     * @param excerpt sanitized log excerpt; must be non-null
     * @return immutable, sanitized {@link FailureEvent}
     * @throws IllegalArgumentException if identity fields are blank, {@code attempts < 0},
     *         or {@code excerpt} is null
     * @implNote Precondition: {@code repository}, {@code runId}, and {@code jobId} are non-blank.
     * Postcondition: returned event has normalized lowercase {@code kind}/{@code stage} and
     * bounded, secret-free {@code evidence}.
     */
    public static FailureEvent normalize(
            String repository,
            String runId,
            String jobId,
            String kind,
            String stage,
            int attempts,
            boolean knownFlaky,
            LogExcerpt excerpt) {
        if (excerpt == null) {
            throw new IllegalArgumentException("excerpt must not be null");
        }
        return normalize(repository, runId, jobId, kind, stage, attempts, knownFlaky, excerpt.asEvidenceText());
    }

    /**
     * Builds a normalized {@link FailureEvent} from raw adapter fields and raw evidence text.
     *
     * @param repository repository in {@code owner/name} form or fixture identifier
     * @param runId workflow run identifier
     * @param jobId failed job identifier
     * @param kind raw failure kind; blank values normalize to {@code "unknown"}
     * @param stage raw pipeline stage; blank values normalize to {@code "unknown"}
     * @param attempts prior retry attempts; must be non-negative
     * @param knownFlaky whether the failure is known to be flaky
     * @param rawEvidence raw evidence or log excerpt; may be null or empty
     * @return immutable, sanitized {@link FailureEvent}
     * @throws IllegalArgumentException if identity fields are blank or {@code attempts < 0}
     * @implNote Precondition: {@code repository}, {@code runId}, and {@code jobId} are non-blank.
     * Postcondition: returned event has normalized lowercase {@code kind}/{@code stage} and
     * bounded, secret-free {@code evidence}.
     */
    public static FailureEvent normalize(
            String repository,
            String runId,
            String jobId,
            String kind,
            String stage,
            int attempts,
            boolean knownFlaky,
            String rawEvidence) {
        String safeRepo = requireCleanIdentity(repository, "repository");
        String safeRunId = requireCleanIdentity(runId, "runId");
        String safeJobId = requireCleanIdentity(jobId, "jobId");
        String normalizedKind = normalizeToken(kind);
        String normalizedStage = normalizeToken(stage);
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts must not be negative");
        }
        String safeEvidence = EvidenceSanitizer.sanitize(rawEvidence);
        return new FailureEvent(
                safeRepo,
                safeRunId,
                safeJobId,
                normalizedKind,
                normalizedStage,
                attempts,
                knownFlaky,
                safeEvidence);
    }

    private static String requireCleanIdentity(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.strip();
    }

    private static String normalizeToken(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.strip().toLowerCase(Locale.ROOT);
    }
}
