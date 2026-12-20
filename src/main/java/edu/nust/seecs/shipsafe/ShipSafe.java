package edu.nust.seecs.shipsafe;

import edu.nust.seecs.shipsafe.concurrency.FailureEventQueue;
import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph;
import edu.nust.seecs.shipsafe.execution.GuardedActionExecutor;
import edu.nust.seecs.shipsafe.execution.JavaFormatFixer;
import edu.nust.seecs.shipsafe.execution.JavacFixValidator;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.GitHubActionsFailureSource;
import edu.nust.seecs.shipsafe.github.GitHubAdapterException;
import edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient;
import edu.nust.seecs.shipsafe.github.SavedLogFailureSource;
import edu.nust.seecs.shipsafe.github.WorkflowJob;
import edu.nust.seecs.shipsafe.policy.Condition;
import edu.nust.seecs.shipsafe.policy.DslParser;
import edu.nust.seecs.shipsafe.policy.DslRuleEngine;
import edu.nust.seecs.shipsafe.policy.ParseResult;
import edu.nust.seecs.shipsafe.policy.RuleSet;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunState;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;
import edu.nust.seecs.shipsafe.telemetry.EvidenceSanitizer;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ShipSafe command-line entry point.
 *
 * <p>Supports:
 * <ul>
 *   <li>No arguments: parses the packaged policy and prints the rule count.</li>
 *   <li>{@code --demo}: runs the offline end-to-end operations demo using {@link DslParser},
 *       {@link DslRuleEngine}, saved fixtures, {@link IncidentWorkerPool}, and {@link GuardedActionExecutor}.</li>
 *   <li>{@code --policy <file>}: parses a supplied policy and reports diagnostics.</li>
 *   <li>{@code --stream [N]}: simulates a seeded stream of events across three workers.</li>
 *   <li>{@code --diagnose}: traces a sample workflow's upstream failures.</li>
 *   <li>{@code --github <owner/repo> <runId> [jobId]}: runs read-only GitHub Actions ingestion
 *       and evaluates the resulting event with {@link DslRuleEngine}.</li>
 * </ul>
 */
public final class ShipSafe {

    private ShipSafe() {
        // Utility entry point; no instances.
    }

    /**
     * Runs the command line, exiting with a nonzero status for invalid input or failed execution.
     *
     * @param args command-line arguments
     * @implNote Precondition: arguments are supplied by the launcher.
     * Postcondition: a command succeeds or the process reports a failure status.
     */
    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    /**
     * Executes one command using caller-provided output streams.
     *
     * @param args command-line arguments (empty for bootstrap)
     * @param out command output
     * @param err diagnostic output
     * @return zero for success, two for invalid input, one for execution failure
     * @throws NullPointerException if an output stream is null
     * @implNote Precondition: output streams are open.
     * Postcondition: all started simulation workers have been stopped.
     */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(err, "err");
        try {
            if (args == null || args.length == 0) {
                out.println("ShipSafe bootstrap ready: " + loadPackagedRuleSet().size() + " policy rules available.");
                return 0;
            }
            switch (args[0]) {
                case "--policy":
                    if (args.length != 2) {
                        return usage(err);
                    }
                    return printPolicy(Path.of(args[1]), out, err);
                case "--diagnose":
                    if (args.length != 1) {
                        return usage(err);
                    }
                    diagnose(out);
                    return 0;
                case "--demo":
                    if (args.length != 1) {
                        return usage(err);
                    }
                    runOfflineDemo(new DslRuleEngine(loadPackagedRuleSet()), out);
                    return 0;
                case "--stream":
                    if (args.length > 2) {
                        return usage(err);
                    }
                    int count;
                    try {
                        count = args.length == 2 ? Integer.parseInt(args[1]) : 12;
                    } catch (NumberFormatException invalidCount) {
                        return usage(err);
                    }
                    if (count < 1) {
                        return usage(err);
                    }
                    stream(new DslRuleEngine(loadPackagedRuleSet()), count, out);
                    return 0;
                case "--github":
                    if (args.length < 3 || args.length > 4
                            || !args[1].matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
                            || !args[2].matches("[1-9][0-9]*")
                            || (args.length == 4 && args[3].isBlank())) {
                        return usage(err);
                    }
                    runReadOnlyGitHubCheck(new DslRuleEngine(loadPackagedRuleSet()),
                            args[1], args[2], args.length == 4 ? args[3] : "auto", out);
                    return 0;
                default:
                    return usage(err);
            }
        } catch (IllegalArgumentException ex) {
            err.println("Invalid input: " + EvidenceSanitizer.sanitize(ex.getMessage()));
            return 2;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            err.println("Command interrupted.");
            return 1;
        } catch (IOException | IllegalStateException | GitHubAdapterException ex) {
            err.println("Command failed: " + EvidenceSanitizer.sanitize(ex.getMessage()));
            return 1;
        }
    }

    private static int usage(PrintStream err) {
        err.println("Usage: ShipSafe [--demo | --policy <file> | --stream [N] | --diagnose"
                + " | --github <owner/repo> <runId> [jobId]]");
        return 2;
    }

    private static int printPolicy(Path path, PrintStream out, PrintStream err) throws IOException {
        ParseResult result = new DslParser().parse(Files.readString(path));
        if (!result.success()) {
            result.diagnostics().forEach(d -> err.println(d.line() + ":" + d.column() + ": " + d.message()));
            return 2;
        }
        RuleSet rules = result.ruleSet().orElseThrow();
        out.println("Parsed " + rules.size() + " policy rules:");
        rules.rules().forEach(rule -> {
            out.print(rule.name() + " priority=" + rule.priority() + " when ");
            Deque<Condition> pending = new ArrayDeque<>();
            pending.push(rule.condition());
            boolean first = true;
            while (!pending.isEmpty()) {
                Condition condition = pending.pop();
                if (condition instanceof Condition.And both) {
                    pending.push(both.right());
                    pending.push(both.left());
                } else {
                    if (!first) {
                        out.print(" and ");
                    }
                    out.print(condition);
                    first = false;
                }
            }
            out.println(" then " + rule.action());
        });
        return 0;
    }

    private static void diagnose(PrintStream out) {
        WorkflowGraph graph = new WorkflowGraph(List.of(
                new WorkflowGraph.Job("deploy", WorkflowGraph.Outcome.SKIPPED, List.of("package")),
                new WorkflowGraph.Job("package", WorkflowGraph.Outcome.SKIPPED, List.of("compile", "lint")),
                new WorkflowGraph.Job("compile", WorkflowGraph.Outcome.FAILED, List.of()),
                new WorkflowGraph.Job("lint", WorkflowGraph.Outcome.SUCCEEDED, List.of())));
        WorkflowGraph.Diagnosis diagnosis = graph.findRootCause("deploy");
        out.println("Root causes for deploy:");
        diagnosis.candidates().forEach(candidate -> out.println(candidate));
        out.println("Complete: " + diagnosis.complete());
        diagnosis.issues().forEach(out::println);
    }

    private static void stream(RuleEngine engine, int count, PrintStream out) throws InterruptedException {
        FailureEventQueue queue = new FailureEventQueue();
        RunStateRepository repository = new RunStateRepository();
        AtomicInteger rejected = new AtomicInteger();
        String[] kinds = {"compilation_error", "network_timeout", "missing_secret", "test_failure"};
        try (IncidentWorkerPool pool = new IncidentWorkerPool(3, queue, engine, repository, (event, decision) -> {
            out.println("[" + Thread.currentThread().getName() + "] Event " + event.runId()
                    + " -> " + decision.ruleName() + " / " + decision.action());
            return new ActionOutcome(new RunKey(event.repository(), event.runId()), decision.ruleName(),
                    decision.action(), RunStatus.OBSERVED, decision.reason(), Instant.now());
        })) {
            pool.start();
            Thread producer = new Thread(() -> {
                Random random = new Random(314);
                for (int i = 0; i < count; i++) {
                    String kind = kinds[random.nextInt(kinds.length)];
                    FailureEvent event = new FailureEvent("simulation/stream", Integer.toString(i + 1), "job",
                            kind, kind.equals("missing_secret") ? "deploy" : kind.equals("test_failure") ? "test" : "build",
                            0, false, "Simulated " + kind);
                    if (!queue.offer(event)) {
                        rejected.incrementAndGet();
                    }
                    try {
                        if ((i + 1) % 3 == 0) {
                            Thread.sleep(15);
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }, "shipsafe-producer");
            producer.start();
            try {
                producer.join();
            } catch (InterruptedException interrupted) {
                producer.interrupt();
                throw interrupted;
            }
            if (!pool.stopAndAwait(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Stream workers did not terminate");
            }
            out.println("Ordered summary:");
            repository.snapshotAll().values().stream()
                    .sorted(Comparator.comparingInt(state -> Integer.parseInt(state.runKey().runId())))
                    .forEach(state -> state.outcomes().forEach(outcome ->
                            out.println("Event " + state.runKey().runId() + " -> " + outcome.ruleName()
                                    + " / " + outcome.action())));
            out.println("Stream complete: produced=" + count + ", processed=" + pool.processedCount()
                    + ", duplicateSkipped=" + pool.duplicateSkippedCount() + ", errors=" + pool.errorCount()
                    + ", rejected=" + rejected.get());
            if (rejected.get() != 0 || pool.errorCount() != 0 || pool.processedCount() != count) {
                throw new IllegalStateException("Stream did not process every event");
            }
        }
    }

    /**
     * Loads and parses the packaged {@code /policies/deployment_rules.dsl} resource via {@link DslParser}.
     *
     * @return parsed {@link RuleSet}
     * @throws IOException if the resource is missing or fails to parse
     * @implNote Precondition: packaged resource is available. Postcondition: returns a complete immutable parsed policy or throws.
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

    private static void runOfflineDemo(RuleEngine engine, PrintStream out) throws InterruptedException {
        SavedLogFailureSource fixtures = new SavedLogFailureSource(Map.of(
                "compile-failure", "Broken.java:2: error: incompatible types: String cannot be converted to int",
                "missing-deploy-setting", "Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing",
                "network-timeout", "ConnectTimeoutException: Read timed out while fetching maven dependency",
                "format-violation", "SpotlessCheck failed: import order violation in demo/Sample.java"
        ));

        AtomicInteger demoAttempt = new AtomicInteger(1);
        GitHubActionsClient offlineClient = new GitHubActionsClient() {
            /** {@inheritDoc} */
            @Override
            public List<WorkflowJob> listRunJobs(String repository, String runId) {
                return List.of();
            }

            /** {@inheritDoc} */
            @Override
            public String fetchJobLog(String repository, String jobId) {
                return "";
            }

            /** {@inheritDoc} */
            @Override
            public void rerunFailedJobs(String repository, String runId) {
                demoAttempt.incrementAndGet();
                out.println("  [GitHub API] Requested rerun-failed-jobs for " + repository + " run " + runId);
            }

            /** {@inheritDoc} */
            @Override
            public String fetchRunConclusion(String repository, String originalRunId) {
                return "success";
            }

            /** {@inheritDoc} */
            @Override
            public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
                return new RunAttemptStatus(demoAttempt.get(), "completed",
                        demoAttempt.get() == 1 ? "failure" : "success");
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
            offerDemo(queue, fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-101", "compile-failure"));
            offerDemo(queue, fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-102", "missing-deploy-setting"));
            offerDemo(queue, fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103", "network-timeout"));
            offerDemo(queue, fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103", "network-timeout"));
            offerDemo(queue, fixtures.load("Hanzila-Nawazz/ship-safe-failure-demo", "demo-104", "format-violation"));
            if (!pool.stopAndAwait(5, TimeUnit.SECONDS) || pool.errorCount() != 0) {
                throw new IllegalStateException("Demo workers failed");
            }
            executor.verifyFollowUp(new RunKey("Hanzila-Nawazz/ship-safe-failure-demo", "demo-103"));

            out.println("ShipSafe offline demo complete: processed=" + pool.processedCount()
                    + ", duplicateSkipped=" + pool.duplicateSkippedCount());
            for (RunState state : repository.snapshotAll().values()) {
                out.println("- " + state.runKey() + " -> " + state.status()
                        + " (" + state.outcomes().get(state.outcomes().size() - 1).summary() + ")");
            }
        }
    }

    private static void offerDemo(FailureEventQueue queue, FailureEvent event) {
        if (!queue.offer(event)) {
            throw new IllegalStateException("Demo queue rejected event");
        }
    }

    private static void runReadOnlyGitHubCheck(RuleEngine engine, String repository, String runId, String jobId, PrintStream out) {
        String token = System.getenv("GITHUB_TOKEN");
        HttpGitHubActionsClient client = new HttpGitHubActionsClient(token);
        GitHubActionsFailureSource source = new GitHubActionsFailureSource(client);
        FailureEvent event = source.load(repository, runId, jobId);
        Decision decision = engine.evaluate(event);
        out.println("Event: " + event.repository() + " run=" + event.runId()
                + " job=" + event.jobId() + " kind=" + event.kind() + " stage=" + event.stage());
        out.println("Decision: rule=" + decision.ruleName() + " action=" + decision.action());
        out.println("Evidence: " + event.evidence());
    }
}
