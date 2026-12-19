package edu.nust.seecs.shipsafe.telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An immutable, bounded, and secret-masked log excerpt.
 *
 * <p>Defensive copies are made on construction and all returned collections are
 * unmodifiable so callers cannot mutate the excerpt after creation.
 *
 * <p>AF: sourceName identifies the source, lines are the retained sanitized
 * physical lines in order, and truncated indicates that the bounds cut content.
 * RI: sourceName is non-blank; lines is immutable, non-null, has at most
 * MAX_LINES entries, contains no line breaks or nulls, and joined length is
 * at most MAX_TOTAL_CHARS.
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

        if (rawLines.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("rawLines must not contain null elements");
        }
        String masked = EvidenceSanitizer.mask(String.join("\n", rawLines));
        List<String> physicalLines = rawLines.isEmpty() ? List.of() : List.of(masked.split("\n", -1));
        for (String line : physicalLines) {
            if (sanitized.size() >= MAX_LINES) {
                wasTruncated = true;
                break;
            }
            String fullSanitized = line.strip();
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
        assert checkRep();
    }

    /**
     * Convenience factory for a single raw log block.
     *
     * @param sourceName non-blank log source name
     * @param rawText raw multi-line log text; may be empty
     * @return immutable, bounded {@link LogExcerpt}
     * @throws IllegalArgumentException if {@code sourceName} is blank or {@code rawText} is null
     * @implNote Precondition: source name is non-blank and text is non-null. Postcondition: returns a bounded immutable excerpt.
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
     * @implNote Precondition: valid excerpt. Postcondition: returns its source identity.
     */
    public String sourceName() {
        assert checkRep();
        String result = sourceName;
        assert checkRep();
        return result;
    }

    /**
     * Returns an unmodifiable list of sanitized log lines.
     *
     * @return immutable list of sanitized lines
     * @implNote Precondition: valid excerpt. Postcondition: returned list cannot mutate the excerpt.
     */
    public List<String> lines() {
        assert checkRep();
        List<String> result = lines;
        assert checkRep();
        return result;
    }

    /**
     * Indicates whether the original log exceeded line or character bounds.
     *
     * @return {@code true} if lines or characters were truncated
     * @implNote Precondition: valid excerpt. Postcondition: returns the recorded truncation flag.
     */
    public boolean isTruncated() {
        assert checkRep();
        boolean result = truncated;
        assert checkRep();
        return result;
    }

    /**
     * Joins the sanitized lines into a single bounded evidence string.
     *
     * @return bounded, sanitized text suitable for {@link edu.nust.seecs.shipsafe.core.FailureEvent}
     * @implNote Precondition: valid excerpt. Postcondition: returns the bounded joined lines.
     */
    public String asEvidenceText() {
        assert checkRep();
        String result = String.join("\n", lines);
        assert checkRep();
        return result;
    }

    /**
     * Compares source identity, retained lines and truncation flag.
     *
     * @param obj object to compare, possibly null
     * @return true if all three recorded values agree
     * @implNote Precondition: valid excerpt. Postcondition: both objects are unchanged.
     */
    @Override
    public boolean equals(Object obj) {
        assert checkRep();
        boolean equal = this == obj || (obj instanceof LogExcerpt other
                && truncated == other.truncated
                && sourceName.equals(other.sourceName)
                && lines.equals(other.lines));
        assert checkRep();
        return equal;
    }

    /**
     * Computes a hash consistent with excerpt equality.
     *
     * @return hash of the three recorded values
     * @implNote Precondition: valid excerpt. Postcondition: excerpt is unchanged.
     */
    @Override
    public int hashCode() {
        assert checkRep();
        int result = Objects.hash(sourceName, lines, truncated);
        assert checkRep();
        return result;
    }

    /**
     * Summarizes the source, retained line count and truncation flag.
     *
     * @return summary without retained log contents
     * @implNote Precondition: valid excerpt. Postcondition: excerpt is unchanged.
     */
    @Override
    public String toString() {
        assert checkRep();
        String result = "LogExcerpt[sourceName=" + sourceName + ", lines=" + lines.size() + ", truncated=" + truncated + "]";
        assert checkRep();
        return result;
    }
    private boolean checkRep() {
        return sourceName != null && !sourceName.isBlank() && lines != null
                && lines.size() <= MAX_LINES && lines.stream().allMatch(
                        line -> line != null && line.indexOf('\n') < 0 && line.indexOf('\r') < 0)
                && String.join("\n", lines).length() <= MAX_TOTAL_CHARS;
    }
}
