package edu.nust.seecs.shipsafe.telemetry;

import java.util.regex.Pattern;

/**
 * Sanitizes and bounds log text before it is stored in a {@link LogExcerpt} or
 * {@link edu.nust.seecs.shipsafe.core.FailureEvent}.
 *
 * <p>Secret tokens, authorization headers, and key-value credentials are masked,
 * control characters are stripped, and oversized excerpts are truncated to a
 * fixed maximum length.
 */
public final class EvidenceSanitizer {

    /** Default maximum character length for sanitized failure evidence. */
    public static final int DEFAULT_MAX_CHARS = 2000;

    private static final String REDACTED = "[REDACTED]";
    private static final String TRUNCATION_SUFFIX = "... [truncated]";

    private static final Pattern GITHUB_TOKEN_PATTERN = Pattern.compile(
            "\\b(?:gh[pousr]_[A-Za-z0-9_]{8,}|github_pat_[A-Za-z0-9_]{12,})\\b");

    private static final Pattern BEARER_PATTERN = Pattern.compile(
            "(?i)(Authorization\\s*:\\s*Bearer\\s+|Bearer\\s+)([A-Za-z0-9._~+/=-]{8,})");

    private static final Pattern BASIC_AUTH_PATTERN = Pattern.compile(
            "(?i)(Authorization\\s*:\\s*Basic\\s+)[A-Za-z0-9+/=]+");

    private static final Pattern AWS_KEY_PATTERN = Pattern.compile("\\b(?:AKIA|ASIA)[A-Z0-9]{16}\\b");
    private static final Pattern PRIVATE_KEY_PATTERN = Pattern.compile(
            "(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?(?:-----END [A-Z ]*PRIVATE KEY-----|\\z)");

    private static final Pattern BASIC_AUTH_URL_PATTERN = Pattern.compile(
            "(https?://)([^:/\\s@]+:[^@/\\s]+)(@)");

    private static final Pattern KEY_VALUE_SECRET_PATTERN = Pattern.compile(
            "(?im)(\\b[A-Z0-9_]*(?:TOKEN|SECRET|PASSWORD|PASSWD|API_KEY|ACCESS_KEY|PRIVATE_KEY)[A-Z0-9_]*[\\\"']?)[ \\t]*([=:])[ \\t]*(\\\"[^\\\"]*\\\"|'[^']*'|[^\\s,;}]+)");

    private EvidenceSanitizer() {
    }

    /**
     * Masks known secret patterns and bounds the text to {@link #DEFAULT_MAX_CHARS}.
     *
     * @param raw raw log or error text; may be null or blank
     * @return sanitized, bounded text; empty string if input is null or blank
     * @implNote Precondition: none. Postcondition: returned text is non-null,
     * contains no unmasked token patterns, and has length at most {@link #DEFAULT_MAX_CHARS}.
     */
    public static String sanitize(String raw) {
        return sanitize(raw, DEFAULT_MAX_CHARS);
    }

    /**
     * Masks known secret patterns and bounds the text to {@code maxChars}.
     *
     * @param raw raw log or error text; may be null or blank
     * @param maxChars maximum allowed length; must be at least {@code TRUNCATION_SUFFIX.length()}
     * @return sanitized, bounded text; empty string if input is null or blank
     * @throws IllegalArgumentException if {@code maxChars} is smaller than the truncation marker
     * @implNote Precondition: {@code maxChars >= 16}. Postcondition: returned string length
     * does not exceed {@code maxChars}.
     */
    public static String sanitize(String raw, int maxChars) {
        if (maxChars < TRUNCATION_SUFFIX.length()) {
            throw new IllegalArgumentException(
                    "maxChars must be at least " + TRUNCATION_SUFFIX.length());
        }
        if (raw == null || raw.isBlank()) {
            return "";
        }

        String masked = mask(raw).strip();

        if (masked.length() <= maxChars) {
            return masked;
        }
        int keep = maxChars - TRUNCATION_SUFFIX.length();
        return masked.substring(0, keep).stripTrailing() + TRUNCATION_SUFFIX;
    }
    // Preserve physical line boundaries until the excerpt applies its own bounds.
    static String mask(String raw) {
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder cleaned = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (ch == '\n' || ch == '\t' || (ch >= 0x20 && ch != 0x7F)) {
                cleaned.append(ch);
            }
        }

        String masked = GITHUB_TOKEN_PATTERN.matcher(cleaned.toString()).replaceAll(REDACTED);
        masked = PRIVATE_KEY_PATTERN.matcher(masked).replaceAll(REDACTED);
        masked = AWS_KEY_PATTERN.matcher(masked).replaceAll(REDACTED);
        masked = BASIC_AUTH_PATTERN.matcher(masked).replaceAll("$1" + REDACTED);
        masked = BEARER_PATTERN.matcher(masked).replaceAll("$1" + REDACTED);
        masked = BASIC_AUTH_URL_PATTERN.matcher(masked).replaceAll("$1" + REDACTED + "$3");
        masked = KEY_VALUE_SECRET_PATTERN.matcher(masked).replaceAll("$1$2" + REDACTED);
        return masked;
    }
}
