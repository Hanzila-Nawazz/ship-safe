package edu.nust.seecs.shipsafe.telemetry;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TelemetryRegressionTest {
    @Test
    void masksJsonCredentials() {
        String secret = "synthetic-password-42";
        String raw = "{\"password\":\"" + secret + "\"}";
        assertFalse(EvidenceSanitizer.sanitize(raw).contains(secret));
    }

    @Test
    void masksMultilineQuotedCredential() {
        String secret = "second-secret-line";
        String raw = "PRIVATE_KEY=\"first-secret-line\n" + secret + "\"";
        assertFalse(EvidenceSanitizer.sanitize(raw).contains(secret),
                "The sanitizer itself handles multiline quoted values");
        assertFalse(LogExcerpt.fromText("build", raw).asEvidenceText().contains(secret),
                "Splitting the log into lines must not expose the remainder of the credential");
    }

    @Test
    void countsEmbeddedNewlinesAgainstExcerptLimit() {
        LogExcerpt excerpt = new LogExcerpt("build", List.of("x\n".repeat(150)));
        assertTrue(excerpt.asEvidenceText().lines().count() <= LogExcerpt.MAX_LINES);
        assertTrue(excerpt.isTruncated());
        LogExcerpt blankLines = new LogExcerpt("build", java.util.Collections.nCopies(150, ""));
        assertEquals(LogExcerpt.MAX_LINES, blankLines.lines().size());
        assertTrue(blankLines.isTruncated());
    }

    @Test
    void masksApiToken() {
        assertMasked("{\"api_token\": \"abc123secret\"}", "abc123secret");
    }

    @Test
    void masksBasicAuthorization() {
        assertMasked("Authorization: Basic dXNlcjpwYXNzd29yZA==", "dXNlcjpwYXNzd29yZA==");
    }

    @Test
    void masksAwsAccessKey() {
        assertMasked("AKIAABCDEFGHIJKLMNOP", "AKIAABCDEFGHIJKLMNOP");
    }

    @Test
    void masksPemBody() {
        assertMasked("-----BEGIN PRIVATE KEY-----\nprivate-body\n-----END PRIVATE KEY-----", "private-body");
    }

    private static void assertMasked(String raw, String secret) {
        assertAll(
                () -> assertFalse(LogExcerpt.fromText("build", raw).asEvidenceText().contains(secret), secret),
                () -> assertFalse(EvidenceSanitizer.sanitize(raw).contains(secret), secret));
        assertEquals("Required deployment secret TOKEN is missing",
                EvidenceSanitizer.sanitize("Required deployment secret TOKEN is missing"));
    }
}
