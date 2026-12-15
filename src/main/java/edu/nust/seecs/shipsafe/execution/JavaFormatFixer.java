package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic, allowlisted fixer for {@code java_format} violations.
 *
 * <p>Sorts Java {@code import} statements alphabetically (regular imports
 * followed by {@code static} imports), strips trailing whitespace on each line,
 * and normalizes line endings to {@code \n} with a single trailing newline.
 * Non-{@code .java} files are left untouched.
 */
public final class JavaFormatFixer implements AllowlistedFixer {

    /** Fixer identifier matching {@code propose_fix("java_format")} in the DSL. */
    public static final String FIXER_NAME = "java_format";

    @Override
    public String name() {
        return FIXER_NAME;
    }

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
     */
    public static String formatJavaSource(String source) {
        String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
        String[] rawLines = normalized.split("\n", -1);
        List<String> result = new ArrayList<>(rawLines.length);

        int i = 0;
        while (i < rawLines.length) {
            String trimmed = rawLines[i].strip();
            if (isImportLine(trimmed)) {
                List<String> regularImports = new ArrayList<>();
                List<String> staticImports = new ArrayList<>();
                while (i < rawLines.length) {
                    String candidate = rawLines[i].strip();
                    if (isImportLine(candidate)) {
                        if (candidate.startsWith("import static ")) {
                            staticImports.add(candidate);
                        } else {
                            regularImports.add(candidate);
                        }
                        i++;
                    } else if (candidate.isEmpty() && i + 1 < rawLines.length && isImportLine(rawLines[i + 1].strip())) {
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

    private static boolean isImportLine(String trimmed) {
        return trimmed.startsWith("import ") && trimmed.endsWith(";");
    }
}
