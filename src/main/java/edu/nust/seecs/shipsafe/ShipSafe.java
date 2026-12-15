package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.execution.GuardedActionExecutor;
import edu.nust.seecs.shipsafe.execution.JavaFormatFixer;
import edu.nust.seecs.shipsafe.execution.JavacFixValidator;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.GitHubActionsFailureSource;
import edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient;
import edu.nust.seecs.shipsafe.github.SavedLogFailureSource;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.policy.DslParser;
import edu.nust.seecs.shipsafe.policy.DslRuleEngine;
import edu.nust.seecs.shipsafe.policy.ParseResult;
import edu.nust.seecs.shipsafe.policy.RuleSet;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunState;
import edu.nust.seecs.shipsafe.state.RunStateRepository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * ShipSafe command-line entry point.
 *
 * <p>Supports:
 * <ul>
 *   <li>No arguments: parses the packaged policy and prints the rule count.</li>
 *   <li>{@code --demo}: runs the offline end-to-end operations demo using {@link DslParser},
 *       {@link DslRuleEngine}, saved fixtures, {@link IncidentWorkerPool}, and {@link GuardedActionExecutor}.</li>
 *   <li>{@code --github <owner/repo> <runId> [jobId]}: runs read-only GitHub Actions ingestion
 *       and evaluates the resulting event with {@link DslRuleEngine}.</li>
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
        if (args == null || args.length == 0) {
            System.out.println("ShipSafe bootstrap ready: " + countRawPackagedRules() + " policy rules available.");
            return;
        }
        RuleSet rules = loadPackagedRuleSet();
        RuleEngine engine = new DslRuleEngine(rules);
        if ("--demo".equals(args[0])) {
            runOfflineDemo(engine);
            return;
        }
        if ("--github".equals(args[0]) && args.length >= 3) {
            String jobId = args.length >= 4 ? args[3] : "auto";
            runReadOnlyGitHubCheck(engine, args[1], args[2], jobId);
            return;
        }
        System.out.println("Usage: ShipSafe [--demo | --github <owner/repo> <runId> [jobId]]");
    }

    private static long countRawPackagedRules() throws IOException {
        try (InputStream input = ShipSafe.class.getResourceAsStream("/policies/deployment_rules.dsl")) {
            if (input == null) {
                throw new IOException("Missing packaged policy: deployment_rules.dsl");
            }
            String dslText = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return dslText.lines().filter(line -> line.stripLeading().startsWith("rule ")).count();
        }
    }

    /**
     * Loads and parses the packaged {@code /policies/deployment_rules.dsl} resource via {@link DslParser}.
     *
     * @return parsed {@link RuleSet}
     * @throws IOException if the resource is missing or fails to parse
     */
    public static RuleSet loadPackagedRuleSet() throws IOException {
        try (InputStream input = ShipSafe.class.getResourceAsStream("/policies/deployment_rules.dsl")) {
            if (input == null) {
                throw new IOException("Missing packaged policy: deployment_rules.dsl");
            }
            String dslText = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            ParseResult result = new DslParser().parse(dslText);
            return result.ruleSet().orElseThrow(() ->
                    new IOException("Invalid packaged policy: " + result.diagnostics()));
        }
    }

    private static void runOfflineDemo(RuleEngine engine) throws InterruptedException {
        SavedLogFailureSource fixtures = new SavedLogFailureSource(Map.of(
                "compile-failure", "Broken.java:2: error: incompatible types: String cannot be converted to int",
                "missing-deploy-setting", "Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing",
                "network-timeout", "ConnectTimeoutException: Read timed out while fetching maven dependency",
                "format-violation", "SpotlessCheck failed: import order violation in demo/Sample.java"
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

            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(2, "completed", "success");
            }
        };

        RunStateRepository repository = new RunStateRepository();
        GuardedActionExecutor executor = new GuardedActionExecutor(
                offlineClient,
                repository,
                Map.of(JavaFormatFixer.FIXER_NAME, new JavaFormatFixer()),
                new JavacFixValidator(),
                (repo, base, branch, title, body, files) -> "https://github.com/" + repo + "/pull/demo-1",
                () -> Map.of("demo/Sample.java", "package demo;\nimport java.util.List;\nimport java.io.IOException;\npublic class Sample {}\n"),
                "main",
                GuardedActionExecutor.DEFAULT_MAX_RETRIES,
                seconds -> { });

        FailureEventQueue queue = new FailureEventQueue();
        try (IncidentWorkerPool pool = new IncidentWorkerPool(2, queue, engine, repository, executor::execute)) {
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

    private static void runReadOnlyGitHubCheck(RuleEngine engine, String repository, String runId, String jobId) {
        String token = System.getenv("GITHUB_TOKEN");
        HttpGitHubActionsClient client = new HttpGitHubActionsClient(token);
        GitHubActionsFailureSource source = new GitHubActionsFailureSource(client);
        FailureEvent event = source.load(repository, runId, jobId);
        Decision decision = engine.evaluate(event);
        System.out.println("Event: " + event.repository() + " run=" + event.runId()
                + " job=" + event.jobId() + " kind=" + event.kind() + " stage=" + event.stage());
        System.out.println("Decision: rule=" + decision.ruleName() + " action=" + decision.action());
        System.out.println("Evidence: " + event.evidence());
    }
}
