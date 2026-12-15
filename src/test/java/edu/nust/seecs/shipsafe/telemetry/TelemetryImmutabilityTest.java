package edu.nust.seecs.shipsafe.telemetry;

import edu.nust.seecs.shipsafe.core.FailureEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TelemetryImmutabilityTest {

    @Test
    void masksTokensAndCredentialsWithoutHidingDiagnostics() {
        String raw = "Authorization: Bearer super_secret_token_12345\n"
                + "GITHUB_TOKEN=ghp_1234567890abcdef123456\n"
                + "API_KEY: my_secret_value_99\n"
                + "https://user:pass123@example.com/repo.git\n"
                + "Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing";

        String sanitized = EvidenceSanitizer.sanitize(raw);

        assertFalse(sanitized.contains("super_secret_token_12345"));
        assertFalse(sanitized.contains("ghp_1234567890abcdef123456"));
        assertFalse(sanitized.contains("my_secret_value_99"));
        assertFalse(sanitized.contains("pass123"));
        assertTrue(sanitized.contains("[REDACTED]"));
        assertTrue(sanitized.contains("Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing"));
    }

    @Test
    void boundsOversizedLogsAndMarksTruncated() {
        List<String> hugeLines = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            hugeLines.add("line-" + i + ": " + "x".repeat(40));
        }

        LogExcerpt excerpt = new LogExcerpt("compile-failure", hugeLines);

        assertTrue(excerpt.isTruncated());
        assertTrue(excerpt.lines().size() <= LogExcerpt.MAX_LINES);
        assertTrue(excerpt.asEvidenceText().length() <= LogExcerpt.MAX_TOTAL_CHARS);
    }

    @Test
    void marksSingleOversizedLineAsTruncated() {
        String oversizedLine = "error: " + "x".repeat(LogExcerpt.MAX_TOTAL_CHARS + 500);
        LogExcerpt excerpt = LogExcerpt.fromText("compile-failure", oversizedLine);

        assertTrue(excerpt.isTruncated());
        assertEquals(1, excerpt.lines().size());
        assertTrue(excerpt.asEvidenceText().endsWith("... [truncated]"));
        assertTrue(excerpt.asEvidenceText().length() <= LogExcerpt.MAX_TOTAL_CHARS);
    }

    @Test
    void handlesEmptyLogsSafely() {
        LogExcerpt empty = LogExcerpt.fromText("empty-job", "");
        assertFalse(empty.isTruncated());
        assertTrue(empty.lines().isEmpty());
        assertEquals("", empty.asEvidenceText());
        assertEquals("", EvidenceSanitizer.sanitize("   \r\n  "));
        assertEquals("", EvidenceSanitizer.sanitize(null));
    }

    @Test
    void defensiveCopiesPreventExternalMutationOfLogExcerpt() {
        List<String> mutableInput = new ArrayList<>(List.of("first error", "second error"));
        LogExcerpt excerpt = new LogExcerpt("test-job", mutableInput);

        mutableInput.add("injected line");
        mutableInput.set(0, "mutated");

        assertEquals(List.of("first error", "second error"), excerpt.lines());
        assertThrows(UnsupportedOperationException.class, () -> excerpt.lines().add("tamper"));
    }

    @Test
    void normalizerValidatesIdentitiesAndRejectsNegativeAttempts() {
        FailureEvent event = TelemetryNormalizer.normalize(
                "  owner/repo ",
                " 48984716873 ",
                " compile-failure ",
                " COMPILATION_ERROR ",
                " BUILD ",
                0,
                false,
                "ghp_secret1234567890 javac failed");

        assertEquals("owner/repo", event.repository());
        assertEquals("48984716873", event.runId());
        assertEquals("compile-failure", event.jobId());
        assertEquals("compilation_error", event.kind());
        assertEquals("build", event.stage());
        assertFalse(event.evidence().contains("ghp_secret1234567890"));

        FailureEvent unknown = TelemetryNormalizer.normalize(
                "owner/repo", "run-1", "job-1", " ", null, 1, true, (String) null);
        assertEquals("unknown", unknown.kind());
        assertEquals("unknown", unknown.stage());
        assertEquals("", unknown.evidence());

        assertThrows(IllegalArgumentException.class, () -> TelemetryNormalizer.normalize(
                " ", "run-1", "job-1", "network_timeout", "build", 0, false, "timeout"));
        assertThrows(IllegalArgumentException.class, () -> TelemetryNormalizer.normalize(
                "owner/repo", "run-1", "job-1", "network_timeout", "build", -1, false, "timeout"));
    }
}
