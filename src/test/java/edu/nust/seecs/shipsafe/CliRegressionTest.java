package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.policy.RuleSet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliRegressionTest {
    @Test
    void bootstrapCountsParsedRulesEvenWhenRuleKeywordHasNewline() throws Exception {
        String policy = "rule\nVALID priority 1 when attempts == 0 then suggest(\"check\");";
        // Simulate another valid packaged policy without modifying any production resource.
        byte[] classBytes;
        try (InputStream input = ShipSafe.class.getResourceAsStream("ShipSafe.class")) {
            classBytes = input.readAllBytes();
        }
        class PackagedPolicyLoader extends ClassLoader {
            PackagedPolicyLoader() {
                super(ShipSafe.class.getClassLoader());
            }
            Class<?> loadCli() {
                return defineClass(ShipSafe.class.getName(), classBytes, 0, classBytes.length);
            }
            @Override
            public InputStream getResourceAsStream(String name) {
                if (name.equals("policies/deployment_rules.dsl")) {
                    return new ByteArrayInputStream(policy.getBytes(StandardCharsets.UTF_8));
                }
                return super.getResourceAsStream(name);
            }
        }
        Class<?> cli = new PackagedPolicyLoader().loadCli();
        RuleSet parsed = (RuleSet) cli.getMethod("loadPackagedRuleSet").invoke(null);
        assertEquals(1, parsed.size());

        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            cli.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
        } finally {
            System.setOut(original);
        }
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("1 policy rules available"),
                () -> "CLI output was: " + output.toString(StandardCharsets.UTF_8));
    }

    @Test
    void invalidGithubArgumentsExitWithoutStackTrace() throws Exception {
        assertBadCommand("--github", "notarepo", "1");
    }

    @Test
    void invalidGithubRepoWithSpacesExitsWithoutStackTrace() throws Exception {
        assertBadCommand("--github", "a b/c", "1");
    }

    @Test
    void unknownCommandExitsNonzero() throws Exception {
        assertBadCommand("--bad");
    }

    private static void assertBadCommand(String... args) throws Exception {
        var command = new java.util.ArrayList<String>(java.util.List.of(
                System.getProperty("java.home") + "/bin/java", "-cp",
                System.getProperty("java.class.path"), ShipSafe.class.getName()));
        command.addAll(java.util.List.of(args));
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertNotEquals(0, process.waitFor(), output);
        assertFalse(output.contains("Exception in thread"), output);
    }

    @Test
    void policyAndNewModes(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        var valid = java.nio.file.Files.writeString(root.resolve("valid.dsl"),
                "rule VALID priority 1 when attempts == 0 then suggest(\"check\");");
        var invalid = java.nio.file.Files.writeString(root.resolve("invalid.dsl"), "rule broken");
        var output = new ByteArrayOutputStream();
        var errors = new ByteArrayOutputStream();
        try (var out = new PrintStream(output); var err = new PrintStream(errors)) {
            assertEquals(0, ShipSafe.run(new String[]{"--policy", valid.toString()}, out, err));
            assertTrue(output.toString().contains("VALID"));
            assertNotEquals(0, ShipSafe.run(new String[]{"--policy", invalid.toString()}, out, err));
            assertTrue(errors.toString().matches("(?s).*1:[0-9]+.*"));
            output.reset();
            assertEquals(0, ShipSafe.run(new String[]{"--stream", "6"}, out, err));
            assertTrue(output.toString().contains("processed=6"));
            assertTrue(output.toString().contains("errors=0"));
            output.reset();
            assertEquals(0, ShipSafe.run(new String[]{"--diagnose"}, out, err));
            assertTrue(output.toString().contains("deploy"));
            assertTrue(output.toString().contains("compile"));
            assertNotEquals(0, ShipSafe.run(new String[]{"--stream", "-1"}, out, err));
        }
    }
    @Test
    void streamPrintsWorkerDecisionsBeforeOrderedSummaryAndRejectsInvalidCount() {
        var output = new ByteArrayOutputStream();
        var errors = new ByteArrayOutputStream();
        try (var out = new PrintStream(output); var err = new PrintStream(errors)) {
            assertEquals(0, ShipSafe.run(new String[]{"--stream", "6"}, out, err));
            String[] parts = output.toString().split("Ordered summary:", 2);
            assertEquals(2, parts.length);
            assertEquals(6, parts[0].lines().filter(line -> line.contains("shipsafe-worker-")).count());
            assertEquals(6, parts[1].lines().filter(line -> line.startsWith("Event ")).count());
            assertEquals(2, ShipSafe.run(new String[]{"--stream", "x"}, out, err));
            assertTrue(errors.toString().startsWith("Usage:"));
        }
    }
}
