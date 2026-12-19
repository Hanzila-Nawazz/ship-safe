package edu.nust.seecs.shipsafe.github;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClassificationRegressionTest {
    @Test
    void ignoresCopiedEnvironmentHeader() {
        String log = """
                Run ./build.sh
                  ./build.sh
                  shell: /usr/bin/bash -e {0}
                  env:
                    NOTE: Connection timed out
                Error: Process completed with exit code 1.
                """;
        assertEquals("unknown", LogClassifier.classify("build", log).kind());
    }

    @Test
    void recognizesTimestampedJavacSyntaxError() {
        String log = "2026-12-12T14:19:33.123Z Main.java:7: error: ';' expected\n";
        assertEquals("compilation_error", LogClassifier.classify("build", log).kind());
    }

    @Test
    void recognizesSurefireTestErrors() {
        String log = "[ERROR] Tests run: 3, Failures: 0, Errors: 1, Skipped: 0\n";
        assertEquals("test_failure", LogClassifier.classify("test", log).kind());
    }

    @Test
    void falseFlakyMarkerDoesNotAuthorizeRetry() {
        String log = "KNOWN_FLAKY=false\njava.lang.AssertionError: expected 5 but got 4";
        var result = LogClassifier.classify("test", log);
        assertEquals("test_failure", result.kind());
        assertFalse(result.knownFlaky());
    }

    @Test
    void autoChoosesFailedJobEvenWhenSuccessfulJobIsNamedAuto() {
        var client = new StubActionsClient() {
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                return List.of(new WorkflowJob("1", "auto", "completed", "success", 1, List.of()),
                        new WorkflowJob("2", "test", "completed", "failure", 1, List.of()));
            }

            @Override
            public String fetchJobLog(String repository, String jobId) {
                return jobId.equals("2") ? "java.lang.AssertionError: failed" : "Connection reset; recovered";
            }
        };
        var event = new GitHubActionsFailureSource(client).load("owner/repo", "1", "auto");
        assertEquals("test", event.jobId());
        assertEquals("test_failure", event.kind());
    }

    @Test
    void recognizesMavenCompileErrorAfterPassingFormatCheck() {
        assertEquals("compilation_error", LogClassifier.classify("build",
                "> Task :spotlessCheck UP-TO-DATE\n[ERROR] /w/A.java:[3,5] ';' expected").kind());
    }

    @Test
    void recognizesMavenCompileError() {
        assertEquals("compilation_error", LogClassifier.classify("build",
                "[ERROR] /w/A.java:[3,5] ';' expected").kind());
    }

    @Test
    void ignoresZeroAdvisories() {
        assertEquals("unknown", LogClassifier.classify("security", "found 0 high severity advisory items").kind());
    }

    @Test
    void zeroSeverityCountsAreIgnoredWithoutRemovingEvidence() {
        for (String log : List.of("0 critical severity vulnerabilities", "0 high severity", "00 critical severity")) {
            var result = LogClassifier.classify("security", log);
            assertEquals("unknown", result.kind());
            assertEquals(log, result.evidenceLines());
        }
        String log = "0 critical severity vulnerabilities, 10 high severity advisory";
        var result = LogClassifier.classify("security", log);
        assertEquals("dependency_vulnerability", result.kind());
        assertEquals(log, result.evidenceLines());
    }
}
