package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.execution.FixValidator;
import edu.nust.seecs.shipsafe.execution.GuardedActionExecutor;
import edu.nust.seecs.shipsafe.execution.JavaFormatFixer;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.GitHubActionsFailureSource;
import edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient;
import edu.nust.seecs.shipsafe.github.SavedLogFailureSource;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunState;
import edu.nust.seecs.shipsafe.state.RunStateRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * ShipSafe command-line entry point.
 *
 * <p>Supports:
 * <ul>
 *   <li>No arguments: prints packaged policy rule count (B1 bootstrap check).</li>
 *   <li>{@code --demo}: runs the offline end-to-end operations demo using saved fixtures.</li>
 *   <li>{@code --github <owner/repo> <runId> [jobId]}: runs read-only GitHub Actions ingestion.</li>
 * </ul>
 */
public final class ShipSafe {

    private ShipSafe() {
        // Utility entry point; no instances.
    }

    /**
     * Runs the ShipSafe CLI.
     *
     * @param args command-line arguments
     * @throws IOException if the packaged policy file cannot be read
     * @throws InterruptedException if the offline demo worker pool is interrupted
     */
    public static void main(String[] args) throws IOException, InterruptedException {
        long ruleCount = countPackagedRules();
        if (args == null || args.length == 0) {
            System.out.println("ShipSafe bootstrap ready: " + ruleCount + " policy rules available.");
            return;
        }
        if ("--demo".equals(args[0])) {
            runOfflineDemo();
            return;
        }
        if ("--github".equals(args[0]) && args.length >= 3) {
            String jobId = args.length >= 4 ? args[3] : "auto";
            runReadOnlyGitHubCheck(args[1], args[2], jobId);
            return;
        }
        System.out.println("Usage: ShipSafe [--demo | --github <owner/repo> <runId> [jobId]]");
    }

    private static long countPackagedRules() throws IOException {
        try (InputStream input = ShipSafe.class.getResourceAsStream("/policies/deployment_rules.dsl")) {
            if (input == null) {
                throw new IOException("Missing packaged policy: deployment_rules.dsl");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                return reader.lines().filter(line -> line.stripLeading().startsWith("rule ")).count();
            }
        }
    }

    private static void runOfflineDemo() throws InterruptedException {
        SavedLogFailureSource fixtures = new SavedLogFailureSource(Map.of(
                "compile-failure", "Broken.java:2: error: incompatible types: String cannot be converted to int",
                "missing-deploy-setting", "Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing",
                "network-timeout", "ConnectTimeoutException: Read timed out while fetching maven dependency",
                "format-violation", "SpotlessCheck failed: import order violation in src/Sample.java"
        ));

        GitHubActionsClient offlineClient = new GitHubActionsClient() {
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                return List.of();
            }

            @Override
            public String fetchJobLog(String repository, String jobId) {
                return "";
            }

            @Override
            public void rerunFailedJobs(String repository, String runId) {
                System.out.println("  [GitHub API] Requested rerun-failed-jobs for " + repository + " run " + runId);
            }

            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "success";
            }
        };

        RunStateRepository repository = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                offlineClient,
                repository,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                proposal -> new FixValidator.ValidationResult(true, "Offline javac validation passed"),
                (repo, base, branch, title, body, files) -> "https://github.com/" + repo + "/pull/demo-1",
                () -> Map.of("src/Sample.java", "import java.util.List;\nimport java.io.IOException;\nclass Sample {}\n"),
                "main",
                GuardedActionExecutor.DEFAULT_MAX_RETRIES);

        FailureEventQueue queue = new FailureEventQueue();
        RuleEngine baselineRules = baselineRuleEngine();

        try (IncidentWorkerPool pool = new IncidentWorkerPool(2, queue, baselineRules, repository, executor::execute)) {
            pool.start();
            queue.offer(fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-101", "compile-failure"));
            queue.offer(fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-102", "missing-deploy-setting"));
            queue.offer(fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103", "network-timeout"));
            queue.offer(fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103", "network-timeout"));
            queue.offer(fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-104", "format-violation"));
            pool.stopAndAwait(5, TimeUnit.SECONDS);
            executor.verifyFollowUp(new RunKey("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103"));

            System.out.println("ShipSafe offline demo complete: processed=" + pool.processedCount()
                    + ", duplicateSkipped=" + pool.duplicateSkippedCount());
            for (RunState state : repository.snapshotAll().values()) {
                System.out.println("- " + state.runKey() + " -> " + state.status()
                        + " (" + state.outcomes().get(state.outcomes().size() - 1).summary() + ")");
            }
        }
    }

    private static void runReadOnlyGitHubCheck(String repository, String runId, String jobId) {
        String token = System.getenv("GITHUB_TOKEN");
        HttpGitHubActionsClient client = new HttpGitHubActionsClient(token);
        GitHubActionsFailureSource source = new GitHubActionsFailureSource(client);
        FailureEvent event = source.load(repository, runId, jobId);
        Decision decision = baselineRuleEngine().evaluate(event);
        System.out.println("Event: " + event.repository() + " run=" + event.runId()
                + " job=" + event.jobId() + " kind=" + event.kind() + " stage=" + event.stage());
        System.out.println("Decision: rule=" + decision.ruleName() + " action=" + decision.action());
        System.out.println("Evidence: " + event.evidence());
    }

    /**
     * Baseline rule evaluator matching the ten Assignment 2 rules for operations wiring
     * until the ANTLR-backed {@code DslRuleEngine} merges into {@code main}.
     */
    static RuleEngine baselineRuleEngine() {
        return event -> switch (event.kind()) {
            case "missing_secret" -> new Decision("MISSING_SECRET",
                    new Action.Escalate("A required deployment secret is unavailable."),
                    "Matched MISSING_SECRET");
            case "dependency_vulnerability" -> new Decision("DEPENDENCY_VULNERABILITY",
                    new Action.Escalate("Review the reported dependency advisory."),
                    "Matched DEPENDENCY_VULNERABILITY");
            case "permission_denied" -> new Decision("PERMISSION_DENIED",
                    new Action.Escalate("Check workflow token permissions."),
                    "Matched PERMISSION_DENIED");
            case "health_check_failure" -> "deploy".equals(event.stage())
                    ? new Decision("DEPLOY_HEALTH_CHECK_FAILED",
                            new Action.Escalate("Deployment health check failed."),
                            "Matched DEPLOY_HEALTH_CHECK_FAILED")
                    : defaultEscalation(event);
            case "network_timeout" -> event.attempts() < 2
                    ? new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "Matched NETWORK_TIMEOUT")
                    : defaultEscalation(event);
            case "api_rate_limit" -> event.attempts() < 2
                    ? new Decision("API_RATE_LIMIT", new Action.Retry(120), "Matched API_RATE_LIMIT")
                    : defaultEscalation(event);
            case "flaky_test" -> event.knownFlaky() && event.attempts() < 1
                    ? new Decision("KNOWN_FLAKY_TEST", new Action.Retry(15), "Matched KNOWN_FLAKY_TEST")
                    : defaultEscalation(event);
            case "format_violation" -> "build".equals(event.stage())
                    ? new Decision("JAVA_FORMAT_VIOLATION",
                            new Action.ProposeFix("java_format"),
                            "Matched JAVA_FORMAT_VIOLATION")
                    : defaultEscalation(event);
            case "compilation_error" -> new Decision("COMPILATION_ERROR",
                    new Action.Suggest("Read the first compiler error and correct the source."),
                    "Matched COMPILATION_ERROR");
            case "test_failure" -> !event.knownFlaky()
                    ? new Decision("ORDINARY_TEST_FAILURE",
                            new Action.Suggest("Reproduce the failing test locally and inspect its assertion."),
                            "Matched ORDINARY_TEST_FAILURE")
                    : defaultEscalation(event);
            default -> defaultEscalation(event);
        };
    }

    private static Decision defaultEscalation(FailureEvent event) {
        return new Decision(
                "DEFAULT",
                new Action.Escalate("Escalate " + event.kind() + " at stage " + event.stage()),
                "No automatic policy matched");
    }
}
