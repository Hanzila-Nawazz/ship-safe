package edu.nust.seecs.shipsafe.telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An immutable, bounded, and secret-masked log excerpt.
 *
 * <p>Defensive copies are made on construction and all returned collections are
 * unmodifiable so callers cannot mutate the excerpt after creation.
 */
public final class LogExcerpt {

    /** Maximum number of lines retained in a single excerpt. */
    public static final int MAX_LINES = 100;

    /** Maximum total character budget across all retained lines. */
    public static final int MAX_TOTAL_CHARS = EvidenceSanitizer.DEFAULT_MAX_CHARS;

    private final String sourceName;
    private final List<String> lines;
    private final boolean truncated;

    /**
     * Builds a sanitized, bounded log excerpt from raw lines.
     *
     * @param sourceName non-blank identifier for the log source (e.g., job or fixture name)
     * @param rawLines non-null list of raw log lines
     * @throws IllegalArgumentException if {@code sourceName} is blank, {@code rawLines} is null,
     *         or {@code rawLines} contains a null element
     * @implNote Precondition: {@code sourceName} is non-blank and {@code rawLines} has no nulls.
     * Postcondition: stored lines are sanitized, bounded by {@link #MAX_LINES} and
     * {@link #MAX_TOTAL_CHARS}, and isolated from caller mutations.
     */
    public LogExcerpt(String sourceName, List<String> rawLines) {
        if (sourceName == null || sourceName.isBlank()) {
            throw new IllegalArgumentException("sourceName must not be blank");
        }
        if (rawLines == null) {
            throw new IllegalArgumentException("rawLines must not be null");
        }

        this.sourceName = sourceName.strip();
        List<String> sanitized = new ArrayList<>();
        int usedChars = 0;
        boolean wasTruncated = false;

        for (String line : rawLines) {
            if (line == null) {
                throw new IllegalArgumentException("rawLines must not contain null elements");
            }
            if (sanitized.size() >= MAX_LINES) {
                wasTruncated = true;
                break;
            }
            String fullSanitized = EvidenceSanitizer.sanitize(line, Integer.MAX_VALUE);
            boolean lineTruncated = fullSanitized.length() > MAX_TOTAL_CHARS;
            String safeLine = lineTruncated
                    ? EvidenceSanitizer.sanitize(fullSanitized, MAX_TOTAL_CHARS)
                    : fullSanitized;
            if (lineTruncated) {
                wasTruncated = true;
            }
            int separatorCost = sanitized.isEmpty() ? 0 : 1;
            if (usedChars + separatorCost + safeLine.length() > MAX_TOTAL_CHARS) {
                int remaining = MAX_TOTAL_CHARS - usedChars - separatorCost;
                if (remaining >= 16) {
                    sanitized.add(EvidenceSanitizer.sanitize(safeLine, remaining));
                }
                wasTruncated = true;
                break;
            }
            sanitized.add(safeLine);
            usedChars += separatorCost + safeLine.length();
        }

        this.lines = List.copyOf(sanitized);
        this.truncated = wasTruncated;
    }

    /**
     * Convenience factory for a single raw log block.
     *
     * @param sourceName non-blank log source name
     * @param rawText raw multi-line log text; may be empty
     * @return immutable, bounded {@link LogExcerpt}
     * @throws IllegalArgumentException if {@code sourceName} is blank or {@code rawText} is null
     */
    public static LogExcerpt fromText(String sourceName, String rawText) {
        if (rawText == null) {
            throw new IllegalArgumentException("rawText must not be null");
        }
        if (rawText.isEmpty()) {
            return new LogExcerpt(sourceName, List.of());
        }
        String normalized = rawText.replace("\r\n", "\n").replace('\r', '\n');
        return new LogExcerpt(sourceName, List.of(normalized.split("\n", -1)));
    }

    /**
     * Returns the log source identifier.
     *
     * @return non-blank source name
     */
    public String sourceName() {
        return sourceName;
    }

    /**
     * Returns an unmodifiable list of sanitized log lines.
     *
     * @return immutable list of sanitized lines
     */
    public List<String> lines() {
        return lines;
    }

    /**
     * Indicates whether the original log exceeded line or character bounds.
     *
     * @return {@code true} if lines or characters were truncated
     */
    public boolean isTruncated() {
        return truncated;
    }

    /**
     * Joins the sanitized lines into a single bounded evidence string.
     *
     * @return bounded, sanitized text suitable for {@link edu.nust.seecs.shipsafe.core.FailureEvent}
     */
    public String asEvidenceText() {
        return String.join("\n", lines);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof LogExcerpt other)) {
            return false;
        }
        return truncated == other.truncated
                && sourceName.equals(other.sourceName)
                && lines.equals(other.lines);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sourceName, lines, truncated);
    }

    @Override
    public String toString() {
        return "LogExcerpt[sourceName=" + sourceName + ", lines=" + lines.size() + ", truncated=" + truncated + "]";
    }
}
