package edu.nust.seecs.shipsafe.execution;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * {@link FixValidator} that compiles proposed {@code .java} files with the
 * JDK {@link JavaCompiler} in an isolated temporary directory before allowing a repair PR.
 */
public final class JavacFixValidator implements FixValidator {
    /**
     * Creates a stateless JavacFixValidator.
     *
     * @implNote Precondition: none. Postcondition: ready to validate candidate source in temporary directories.
     */
    public JavacFixValidator() { }

    /** {@inheritDoc} */
    @Override
    public ValidationResult validate(FixProposal proposal) {
        if (proposal == null || proposal.updatedFiles().isEmpty()) {
            return new ValidationResult(false, "No updated files to validate");
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return new ValidationResult(false, "System JavaCompiler is unavailable in this runtime");
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("shipsafe-validate-");
            List<String> javaFiles = new ArrayList<>();
            for (Map.Entry<String, String> entry : proposal.updatedFiles().entrySet()) {
                if (!entry.getKey().endsWith(".java")) {
                    continue;
                }
                Path target = tempDir.resolve(entry.getKey()).normalize();
                if (!target.startsWith(tempDir)) {
                    return new ValidationResult(false, "Rejected path traversal in proposal: " + entry.getKey());
                }
                Files.createDirectories(target.getParent());
                Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8);
                javaFiles.add(target.toString());
            }
            if (javaFiles.isEmpty()) {
                return new ValidationResult(false, "Proposal contains no .java files to compile");
            }

            ByteArrayOutputStream errBuffer = new ByteArrayOutputStream();
            List<String> arguments = new ArrayList<>(List.of("--release", "17", "-proc:none"));
            arguments.addAll(javaFiles);
            int exitCode = compiler.run(null, null, errBuffer, arguments.toArray(String[]::new));
            if (exitCode == 0) {
                return new ValidationResult(true, "javac compiled " + javaFiles.size() + " file(s) cleanly");
            }
            String diagnostics = errBuffer.toString(StandardCharsets.UTF_8).strip();
            return new ValidationResult(false, "javac failed (exit " + exitCode + "): " + diagnostics);
        } catch (IOException ex) {
            return new ValidationResult(false, "Validation I/O error: " + ex.getMessage());
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
