package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, allowlisted fixer for {@code java_format} violations.
 *
 * <p>Sorts Java {@code import} statements alphabetically (regular imports
 * followed by {@code static} imports), strips trailing whitespace on each line,
 * and normalizes line endings to {@code \n} with a single trailing newline.
 * Non-{@code .java} files are left untouched.
 */
public final class JavaFormatFixer implements AllowlistedFixer {
    /**
     * Creates a stateless JavaFormatFixer.
     *
     * @implNote Precondition: none. Postcondition: ready to format candidate Java source.
     */
    public JavaFormatFixer() { }

    /** Fixer identifier matching {@code propose_fix("java_format")} in the DSL. */
    public static final String FIXER_NAME = "java_format";

    /** {@inheritDoc} */
    @Override
    public String name() {
        return FIXER_NAME;
    }

    /** {@inheritDoc} */
    @Override
    public FixProposal prepareFix(FailureEvent event, Map<String, String> sourceFiles) {
        if (event == null || sourceFiles == null) {
            throw new IllegalArgumentException("event and sourceFiles must not be null");
        }
        Map<String, String> updated = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : sourceFiles.entrySet()) {
            String path = entry.getKey();
            String content = entry.getValue();
            if (path == null || content == null || !path.endsWith(".java")) {
                continue;
            }
            String formatted = formatJavaSource(content);
            if (!formatted.equals(content)) {
                updated.put(path, formatted);
            }
        }
        return new FixProposal(
                FIXER_NAME,
                "Normalized Java import order and trailing whitespace across " + updated.size() + " file(s)",
                updated);
    }

    /**
     * Formats Java source deterministically: sorts contiguous import blocks and trims trailing spaces.
     *
     * @param source original Java source text
     * @return formatted Java source text
     * @throws NullPointerException if source is null
     * @implNote Precondition: source is non-null. Postcondition: only header imports are reordered and whitespace normalized.
     */
    public static String formatJavaSource(String source) {
        String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
        String[] rawLines = normalized.split("\n", -1);
        List<String> result = new ArrayList<>(rawLines.length);

        Set<Integer> imports = headerImports(normalized);
        int i = 0;
        while (i < rawLines.length) {
            String trimmed = rawLines[i].strip();
            if (imports.contains(i)) {
                List<String> regularImports = new ArrayList<>();
                List<String> staticImports = new ArrayList<>();
                while (i < rawLines.length) {
                    String candidate = rawLines[i].strip();
                    if (imports.contains(i)) {
                        if (candidate.startsWith("import static ")) {
                            staticImports.add(candidate);
                        } else {
                            regularImports.add(candidate);
                        }
                        i++;
                    } else if (candidate.isEmpty() && i + 1 < rawLines.length && imports.contains(i + 1)) {
                        i++;
                    } else {
                        break;
                    }
                }
                regularImports.sort(Comparator.naturalOrder());
                staticImports.sort(Comparator.naturalOrder());
                result.addAll(regularImports);
                if (!regularImports.isEmpty() && !staticImports.isEmpty()) {
                    result.add("");
                }
                result.addAll(staticImports);
                continue;
            }
            result.add(rawLines[i].stripTrailing());
            i++;
        }

        while (!result.isEmpty() && result.get(result.size() - 1).isEmpty()) {
            result.remove(result.size() - 1);
        }
        return String.join("\n", result) + "\n";
    }

    // Stop at the first token outside the package/import header. Comments are consumed
    // as complete tokens, so their contents cannot be mistaken for imports.
    private static final Pattern HEADER_TOKEN = Pattern.compile(
            "\\s+|//[^\\n]*|/\\*.*?\\*/|(?:package|import)\\s+[^;\\n]+;",
            Pattern.DOTALL);

    private static Set<Integer> headerImports(String source) {
        Set<Integer> imports = new HashSet<>();
        Matcher matcher = HEADER_TOKEN.matcher(source);
        int offset = 0;
        int line = 0;
        while (offset < source.length()) {
            matcher.region(offset, source.length());
            if (!matcher.lookingAt()) {
                break;
            }
            String token = matcher.group();
            int end = matcher.end();
            int lineStart = source.lastIndexOf('\n', offset - 1) + 1;
            int lineEnd = source.indexOf('\n', end);
            if (lineEnd < 0) {
                lineEnd = source.length();
            }
            if (token.startsWith("import ") && source.substring(lineStart, offset).isBlank()
                    && source.substring(end, lineEnd).isBlank()) {
                imports.add(line);
            }
            line += (int) token.chars().filter(ch -> ch == '\n').count();
            offset = end;
        }
        return imports;
    }
}
