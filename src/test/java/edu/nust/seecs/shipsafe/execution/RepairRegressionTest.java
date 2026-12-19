package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class RepairRegressionTest {
    @Test
    void formattingPreservesTextBlockContents(@TempDir Path root) throws Exception {
        String original = "public class Sample {\n"
                + "  public static String value() {\n"
                + "    return \"\"\"\n"
                + "      import z.Z;\n"
                + "      import a.A;\n"
                + "      \"\"\";\n"
                + "  }\n}\n";
        var event = new FailureEvent("owner/repo", "42", "lint", "format_violation", "build",
                0, false, "format violation");
        var proposal = new JavaFormatFixer().prepareFix(event, Map.of("Sample.java", original));
        // A valid formatting fix may leave an already-clean file unchanged.
        String updated = proposal.updatedFiles().getOrDefault("Sample.java", original);
        assertEquals(compileAndRead(root.resolve("before"), original),
                compileAndRead(root.resolve("after"), updated),
                "A formatting change must preserve the text block's runtime value");
    }

    private static String compileAndRead(Path directory, String source) throws Exception {
        Files.createDirectory(directory);
        Path file = Files.writeString(directory.resolve("Sample.java"), source);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "--release", "17", "-d", directory.toString(), file.toString()));
        try (URLClassLoader loader = new URLClassLoader(new URL[]{directory.toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            return (String) loader.loadClass("Sample").getMethod("value").invoke(null);
        }
    }

    @Test
    void validatorEnforcesProjectJava17Target() {
        // List.getFirst was introduced in Java 21; this source cannot compile against Java 17.
        var proposal = new FixProposal("java_format", "format",
                Map.of("Sample.java", "class Sample { String f() { return java.util.List.of(\"x\").getFirst(); } }"));
        assertFalse(new JavacFixValidator().validate(proposal).passed());
    }

    @Test
    void preservesImportsInsideBlockComments() {
        String comment = "/*\nimport z.Z;\nimport a.A;\n*/";
        String source = comment + "\nimport java.util.List;\nimport java.io.IOException;\nclass Sample {}\n";
        assertEquals(comment + "\nimport java.io.IOException;\nimport java.util.List;\nclass Sample {}\n",
                JavaFormatFixer.formatJavaSource(source));
    }

}
