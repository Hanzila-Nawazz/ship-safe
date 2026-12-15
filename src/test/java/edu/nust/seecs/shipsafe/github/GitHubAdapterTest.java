package edu.nust.seecs.shipsafe.github;

import edu.nust.seecs.shipsafe.core.FailureEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubAdapterTest {

    private static final String COMPILE_FAILURE_LOG = """
            Run cat > Broken.java <<'JAVA'
              cat > Broken.java <<'JAVA'
              class Broken {
                  int value = "not a number";
              }
              JAVA
              javac Broken.java
              shell: /usr/bin/bash -e {0}
            Broken.java:2: error: incompatible types: String cannot be converted to int
                int value = "not a number";
                            ^
            1 error
            """;

    private static final String TEST_FAILURE_LOG = """
            Run cat > DemoTest.java <<'JAVA'
              java DemoTest.java
              shell: /usr/bin/bash -e {0}
            Exception in thread "main" java.lang.AssertionError: Expected 5 but was 4
            \tat DemoTest.main(DemoTest.java:5)
            Error: Process completed with exit code 1.
            """;

    private static final String MISSING_SECRET_LOG = """
            Run if [ -z "${SHIPSAFE_DEMO_DEPLOY_TOKEN:-}" ]; then
              if [ -z "${SHIPSAFE_DEMO_DEPLOY_TOKEN:-}" ]; then
                echo 'Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing' >&2
                exit 1
              fi
              shell: /usr/bin/bash -e {0}
            Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing
            Error: Process completed with exit code 1.
            """;

    private static final String COMMAND_ONLY_ECHO_LOG = """
            Run if [ -z "${SHIPSAFE_DEMO_DEPLOY_TOKEN:-}" ]; then
              echo 'Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing' >&2
              exit 1
              shell: /usr/bin/bash -e {0}
            Error: Process completed with exit code 1.
            """;

    @Test
    void classifiesCapturedDemoLogsAccurately() {
        SavedLogFailureSource source = new SavedLogFailureSource(Map.of(
                "compile-failure", COMPILE_FAILURE_LOG,
                "test-failure", TEST_FAILURE_LOG,
                "missing-deploy-setting", MISSING_SECRET_LOG));

        FailureEvent compile = source.load("Hanzila-Nawazz/ship-safe-failure-demo", "48984716873", "compile-failure");
        assertEquals("compilation_error", compile.kind());
        assertEquals("build", compile.stage());
        assertTrue(compile.evidence().contains("incompatible types"));

        FailureEvent testFail = source.load("Hanzila-Nawazz/ship-safe-failure-demo", "48984716873", "test-failure");
        assertEquals("test_failure", testFail.kind());
        assertEquals("test", testFail.stage());
        assertFalse(testFail.knownFlaky());

        FailureEvent missingSecret = source.load("Hanzila-Nawazz/ship-safe-failure-demo", "48984716873", "missing-deploy-setting");
        assertEquals("missing_secret", missingSecret.kind());
        assertEquals("deploy", missingSecret.stage());
    }

    @Test
    void retainsTheCompilerDiagnosticAfterLongRunnerSetup() {
        String log = "Runner setup information\n".repeat(150)
                + "2026-12-12T14:19:33Z Broken.java:2: error: incompatible types: String cannot be converted to int\n";
        SavedLogFailureSource source = new SavedLogFailureSource(Map.of("compile-failure", log));

        FailureEvent event = source.load("owner/repo", "48984716873", "compile-failure");

        assertEquals("compilation_error", event.kind());
        assertTrue(event.evidence().contains("Broken.java:2: error: incompatible types"));
    }

    @Test
    void echoedScriptCommandAloneIsInsufficientEvidenceForMissingSecret() {
        LogClassifier.Classification classification = LogClassifier.classify("missing-deploy-setting", COMMAND_ONLY_ECHO_LOG);
        assertEquals("unknown", classification.kind());
    }

    @Test
    void ignoresAnAssertionInTheTimestampedScriptEcho() {
        String log = """
                2026-12-12T14:19:32.0914276Z ##[group]Run cat > DemoTest.java
                2026-12-12T14:19:32.0922058Z \u001b[36;1m  throw new AssertionError("example");\u001b[0m
                2026-12-12T14:19:32.1428175Z shell: /usr/bin/bash -e {0}
                2026-12-12T14:19:32.1429000Z env:
                2026-12-12T14:19:32.1429100Z   FAILURE_NOTE: AssertionError
                2026-12-12T14:19:32.1429251Z ##[endgroup]
                2026-12-12T14:19:35.5721210Z Error: Process completed with exit code 1.
                """;

        LogClassifier.Classification classification = LogClassifier.classify("test-failure", log);

        assertEquals("unknown", classification.kind());
        assertFalse(classification.evidenceLines().contains("AssertionError"));
    }

    @Test
    void preservesActualOutputAfterTheTimestampedScriptEcho() {
        String log = "Runner setup information\n".repeat(150) + """
                2026-12-12T14:19:31.2584324Z ##[group]Run ./deploy.sh
                2026-12-12T14:19:31.2588228Z \u001b[36;1m  echo 'Required deployment secret DEMO_TOKEN is missing'\u001b[0m
                2026-12-12T14:19:31.3402398Z shell: /usr/bin/bash -e {0}
                2026-12-12T14:19:31.3404118Z ##[endgroup]
                2026-12-12T14:19:31.3730000Z ##[group]Deployment output
                2026-12-12T14:19:31.3752823Z Required deployment secret DEMO_TOKEN is missing
                2026-12-12T14:19:31.3760000Z ##[endgroup]
                """;

        SavedLogFailureSource source = new SavedLogFailureSource(Map.of("deploy", log));
        FailureEvent event = source.load("owner/repo", "run-1", "deploy");

        assertEquals("missing_secret", event.kind());
        assertTrue(event.evidence().contains("Z Required deployment secret DEMO_TOKEN is missing"));
        assertFalse(event.evidence().contains("echo "));
    }

    @Test
    void githubSourceSelectsFailedJobAndMasksTokens() {
        GitHubActionsClient fakeClient = new GitHubActionsClient() {
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                return List.of(
                        new WorkflowJob("101", "lint", "completed", "success", 1, List.of()),
                        new WorkflowJob("102", "compile-failure", "completed", "failure", 1, List.of("Compile Java")));
            }

            @Override
            public String fetchJobLog(String repository, String jobId) {
                return "GITHUB_TOKEN=ghp_supersecret1234567890\n" + COMPILE_FAILURE_LOG;
            }

            @Override
            public void rerunFailedJobs(String repository, String runId) {
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "failure";
            }
        };

        GitHubActionsFailureSource source = new GitHubActionsFailureSource(fakeClient);
        FailureEvent event = source.load("Hanzila-Nawazz/ship-safe-failure-demo", "48984716873", "auto");

        assertEquals("compilation_error", event.kind());
        assertEquals("build", event.stage());
        assertEquals("compile-failure", event.jobId());
        assertFalse(event.evidence().contains("ghp_supersecret1234567890"));
        assertTrue(event.evidence().contains("[REDACTED]"));
    }

    @Test
    void missingAccessOrMissingLogsEscalateSafelyAsUnknown() {
        GitHubActionsClient unauthorizedClient = new GitHubActionsClient() {
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                throw new GitHubAdapterException(403, "Forbidden");
            }

            @Override
            public String fetchJobLog(String repository, String jobId) {
                throw new GitHubAdapterException(404, "Not Found");
            }

            @Override
            public void rerunFailedJobs(String repository, String runId) {
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "unknown";
            }
        };

        GitHubActionsFailureSource source = new GitHubActionsFailureSource(unauthorizedClient);
        FailureEvent event = source.load("owner/repo", "999", "compile-failure");

        assertEquals("unknown", event.kind());
        assertTrue(event.evidence().contains("HTTP 403"));
    }

    @Test
    void parsesGitHubJobsJsonResponse() {
        String json = """
                {
                  "total_count": 2,
                  "jobs": [
                    {
                      "id": 55501,
                      "run_id": 48984716873,
                      "name": "compile-failure",
                      "status": "completed",
                      "conclusion": "failure",
                      "run_attempt": 1
                    },
                    {
                      "id": 55502,
                      "run_id": 48984716873,
                      "name": "deploy",
                      "status": "queued",
                      "conclusion": null,
                      "run_attempt": 1
                    }
                  ]
                }
                """;
        List<WorkflowJob> jobs = HttpGitHubActionsClient.parseJobsJson(json);
        assertEquals(2, jobs.size());
        assertEquals("55501", jobs.get(0).jobId());
        assertTrue(jobs.get(0).isFailure());
        assertEquals("", jobs.get(1).conclusion());
    }

    @Test
    void parsesRealGitHubFieldOrderAcrossThreeJobs() {
        String realShapeJson = """
                {
                  "total_count": 3,
                  "jobs": [
                    {
                      "id": 48984720001,
                      "run_id": 48984716873,
                      "workflow_name": "ShipSafe Demo Failures",
                      "head_branch": "main",
                      "run_attempt": 1,
                      "status": "completed",
                      "conclusion": "failure",
                      "started_at": "2026-12-12T10:00:00Z",
                      "completed_at": "2026-12-12T10:00:15Z",
                      "name": "compile-failure",
                      "steps": [
                        {"name": "Compile Java", "status": "completed", "conclusion": "failure", "number": 1}
                      ]
                    },
                    {
                      "id": 48984720002,
                      "run_id": 48984716873,
                      "workflow_name": "ShipSafe Demo Failures",
                      "head_branch": "main",
                      "run_attempt": 1,
                      "status": "completed",
                      "conclusion": "failure",
                      "started_at": "2026-12-12T10:00:00Z",
                      "completed_at": "2026-12-12T10:00:18Z",
                      "name": "test-failure",
                      "steps": [
                        {"name": "Run a Java test", "status": "completed", "conclusion": "failure", "number": 1}
                      ]
                    },
                    {
                      "id": 48984720003,
                      "run_id": 48984716873,
                      "workflow_name": "ShipSafe Demo Failures",
                      "head_branch": "main",
                      "run_attempt": 1,
                      "status": "completed",
                      "conclusion": "failure",
                      "started_at": "2026-12-12T10:00:00Z",
                      "completed_at": "2026-12-12T10:00:12Z",
                      "name": "missing-deploy-setting",
                      "steps": [
                        {"name": "Validate deployment settings", "status": "completed", "conclusion": "failure", "number": 1}
                      ]
                    }
                  ]
                }
                """;

        List<WorkflowJob> jobs = HttpGitHubActionsClient.parseJobsJson(realShapeJson);
        assertEquals(3, jobs.size());
        assertEquals(List.of("48984720001", "48984720002", "48984720003"),
                jobs.stream().map(WorkflowJob::jobId).toList());
        assertEquals(List.of("compile-failure", "test-failure", "missing-deploy-setting"),
                jobs.stream().map(WorkflowJob::name).toList());
        assertEquals(List.of("failure", "failure", "failure"),
                jobs.stream().map(WorkflowJob::conclusion).toList());
        assertEquals(List.of("Compile Java"), jobs.get(0).failedSteps());
    }
}
