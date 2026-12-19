package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.concurrency.IncidentWorkerPool;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.github.GitHubActionsClient;
import edu.nust.seecs.shipsafe.github.GitHubAdapterException;
import edu.nust.seecs.shipsafe.state.ActionOutcome;
import edu.nust.seecs.shipsafe.state.RunKey;
import edu.nust.seecs.shipsafe.state.RunStateRepository;
import edu.nust.seecs.shipsafe.state.RunStatus;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Guarded {@link ActionExecutor} that enforces retry caps, an explicit fixer allowlist,
 * pre-PR validation, atomic action claims in {@link RunStateRepository}, and
 * follow-up run verification.
 */
public final class GuardedActionExecutor implements ActionExecutor {

    /** Default maximum prior retries permitted before escalating. */
    public static final int DEFAULT_MAX_RETRIES = 2;

    private final GitHubActionsClient gitHubClient;
    private final RunStateRepository repository;
    private final Map<String, AllowlistedFixer> allowlistedFixers;
    private final FixValidator fixValidator;
    private final RepairGateway repairGateway;
    private final Supplier<Map<String, String>> candidateFilesSupplier;
    private final String baseBranch;
    private final int maxRetries;
    private final Sleeper sleeper;
    private final Map<RunKey, Object> followUpLocks = new ConcurrentHashMap<>();
    private final Map<RunKey, Integer> expectedFollowUpAttempt = new ConcurrentHashMap<>();
    private final Map<RunKey, String> repairPullRequests = new ConcurrentHashMap<>();

    /**
     * Creates a guarded executor with all safety boundaries configured.
     *
     * @param gitHubClient GitHub Actions client for retries and follow-up observation
     * @param repository synchronized run-state repository
     * @param allowlistedFixers map of allowed fixer names to deterministic fixers
     * @param fixValidator validator run before opening any repair PR
     * @param repairGateway gateway for opening repair PRs on a separate branch
     * @param candidateFilesSupplier supplier of candidate files for deterministic repair
     * @param baseBranch protected target branch for repair PRs (e.g., {@code main})
     * @param maxRetries maximum allowed prior attempts for retries
     * @throws IllegalArgumentException if a dependency is null, branch blank or maxRetries negative
     * @implNote Precondition: dependencies are non-null and base branch is non-blank. Postcondition: configured executor with default delay strategy.
     */
    public GuardedActionExecutor(
            GitHubActionsClient gitHubClient,
            RunStateRepository repository,
            Map<String, AllowlistedFixer> allowlistedFixers,
            FixValidator fixValidator,
            RepairGateway repairGateway,
            Supplier<Map<String, String>> candidateFilesSupplier,
            String baseBranch,
            int maxRetries) {
        this(gitHubClient, repository, allowlistedFixers, fixValidator, repairGateway,
                candidateFilesSupplier, baseBranch, maxRetries, seconds -> Thread.sleep(seconds * 1000L));
    }

    /**
     * Creates a guarded executor with an explicit {@link Sleeper} for bounded retry delays
     * and follow-up polling.
     * @param gitHubClient client for retries and follow-up
     * @param repository shared run state
     * @param allowlistedFixers explicitly allowed deterministic fixers
     * @param fixValidator validates proposed file edits
     * @param repairGateway opens reviewed repair PRs
     * @param candidateFilesSupplier supplies candidate source files
     * @param baseBranch protected target branch
     * @param maxRetries maximum prior retries permitted
     * @param sleeper delay strategy
     * @throws IllegalArgumentException if a dependency is null, branch blank or maxRetries negative
     * @throws NullPointerException if allowlist contains null keys or values
     * @implNote Precondition: dependencies are non-null, branch is non-blank and limit is non-negative. Postcondition: executor owns a defensive allowlist copy and empty follow-up maps.
     */
    public GuardedActionExecutor(
            GitHubActionsClient gitHubClient,
            RunStateRepository repository,
            Map<String, AllowlistedFixer> allowlistedFixers,
            FixValidator fixValidator,
            RepairGateway repairGateway,
            Supplier<Map<String, String>> candidateFilesSupplier,
            String baseBranch,
            int maxRetries,
            Sleeper sleeper) {
        if (gitHubClient == null || repository == null || allowlistedFixers == null
                || fixValidator == null || repairGateway == null || candidateFilesSupplier == null
                || sleeper == null) {
            throw new IllegalArgumentException("executor dependencies must not be null");
        }
        if (baseBranch == null || baseBranch.isBlank()) {
            throw new IllegalArgumentException("baseBranch must not be blank");
        }
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        this.gitHubClient = gitHubClient;
        this.repository = repository;
        this.allowlistedFixers = Map.copyOf(allowlistedFixers);
        this.fixValidator = fixValidator;
        this.repairGateway = repairGateway;
        this.candidateFilesSupplier = candidateFilesSupplier;
        this.baseBranch = baseBranch.strip();
        this.maxRetries = maxRetries;
        this.sleeper = sleeper;
    }

    /** {@inheritDoc} */
    @Override
    public ActionOutcome execute(FailureEvent event, Decision decision) {
        if (event == null || decision == null) {
            throw new IllegalArgumentException("event and decision must not be null");
        }
        RunKey runKey = new RunKey(event.repository(), event.runId());
        String actionKey = IncidentWorkerPool.actionKeyFor(event, decision);
        boolean workerHoldsClaim = IncidentWorkerPool.holdsActiveClaim(runKey, actionKey);

        if (!workerHoldsClaim && !repository.claim(runKey, actionKey)) {
            return escalationOutcome(runKey, decision.ruleName(), "Duplicate action suppressed for key " + actionKey);
        }

        Action action = decision.action();
        ActionOutcome outcome;
        if (action instanceof Action.Retry retry) {
            outcome = executeRetry(event, decision, runKey, retry);
        } else if (action instanceof Action.ProposeFix proposeFix) {
            outcome = executeRepair(event, decision, runKey, proposeFix);
        } else {
            String summary;
            if (action instanceof Action.Suggest suggest) {
                summary = suggest.message();
            } else if (action instanceof Action.Escalate escalate) {
                summary = escalate.message();
            } else {
                summary = decision.reason();
            }
            outcome = new ActionOutcome(
                    runKey,
                    decision.ruleName(),
                    new Action.Escalate(summary),
                    RunStatus.ESCALATED,
                    summary,
                    Instant.now());
        }
        if (!workerHoldsClaim) {
            repository.record(outcome);
        }
        return outcome;
    }

    /**
     * Observes the follow-up status of a retried or repaired run and updates {@link RunStateRepository}.
     * Keeps {@code in_progress}/{@code queued} runs pending without escalating.
     *
     * @param runKey non-null run identifier
     * @return {@link ActionOutcome} reflecting the observed or still-pending state
     * @throws IllegalArgumentException if runKey is null
     * @implNote Precondition: non-null run key. Postcondition: returns an observed or pending outcome.
     */
    public ActionOutcome verifyFollowUp(RunKey runKey) {
        return verifyFollowUp(runKey, 1, 0);
    }

    /**
     * Polls up to {@code maxPolls} times for a follow-up run to finish, waiting
     * {@code pollIntervalSeconds} between polls while the run remains in progress.
     *
     * @param runKey non-null run identifier
     * @param maxPolls positive maximum poll attempts
     * @param pollIntervalSeconds non-negative pause between polls
     * @return {@link ActionOutcome} reflecting completion or remaining pending state
     * @throws IllegalArgumentException for null runKey or invalid polling bounds
     * @implNote Precondition: valid run key and polling bounds. Postcondition: terminal follow-up is recorded at most once.
     */
    public ActionOutcome verifyFollowUp(RunKey runKey, int maxPolls, int pollIntervalSeconds) {
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        if (maxPolls < 1 || pollIntervalSeconds < 0) {
            throw new IllegalArgumentException("maxPolls must be >= 1 and pollIntervalSeconds >= 0");
        }
        synchronized (followUpLocks.computeIfAbsent(runKey, ignored -> new Object())) {
            return pollFollowUp(runKey, maxPolls, pollIntervalSeconds);
        }
    }

    private ActionOutcome pollFollowUp(RunKey runKey, int maxPolls, int pollIntervalSeconds) {
        Optional<ActionOutcome> completed = repository.find(runKey)
                .map(state -> state.outcomes())
                .filter(outcomes -> !outcomes.isEmpty())
                .map(outcomes -> outcomes.get(outcomes.size() - 1))
                .filter(outcome -> "FOLLOW_UP".equals(outcome.ruleName())
                        && (outcome.status() == RunStatus.RESOLVED || outcome.status() == RunStatus.ESCALATED));
        if (completed.isPresent()) {
            return completed.get();
        }

        try {
            String conclusion = "in_progress";
            String repairPullRequest = repairPullRequests.get(runKey);
            int expectedAttempt = repairPullRequest == null ? expectedFollowUpAttempt.getOrDefault(runKey, 1) : 1;
            for (int poll = 0; poll < maxPolls; poll++) {
                Optional<String> followUpRun = repairPullRequest == null
                        ? Optional.of(runKey.runId()) : findRepairRun(runKey, repairPullRequest);
                if (followUpRun.isEmpty()) {
                    conclusion = "awaiting_repair_workflow";
                } else {
                    String observedRun = followUpRun.get();
                    GitHubActionsClient.RunAttemptStatus snapshot =
                            gitHubClient.fetchRunAttemptStatus(runKey.repository(), observedRun);
                    if (snapshot.runAttempt() < expectedAttempt) {
                        conclusion = "awaiting_attempt_" + expectedAttempt;
                    } else {
                        conclusion = snapshot.conclusion();
                        if (!isPendingConclusion(conclusion)) {
                            return recordFollowUp(runKey, observedRun, snapshot);
                        }
                    }
                }
                if (poll + 1 < maxPolls && pollIntervalSeconds > 0) {
                    sleeper.sleepSeconds(pollIntervalSeconds);
                }
            }
            RunStatus currentStatus = repository.find(runKey)
                    .map(state -> state.status())
                    .orElse(RunStatus.RETRY_REQUESTED);
            return new ActionOutcome(
                    runKey,
                    "FOLLOW_UP",
                    new Action.Suggest("Follow-up run is still " + conclusion),
                    currentStatus,
                    "Follow-up run " + runKey.runId() + " is still pending (conclusion=" + conclusion + ")",
                    Instant.now());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return recordEscalation(
                    runKey,
                    "FOLLOW_UP",
                    "Follow-up verification interrupted");
        } catch (GitHubAdapterException ex) {
            return recordEscalation(
                    runKey,
                    "FOLLOW_UP",
                    "Follow-up verification failed: " + ex.getMessage());
        }
    }

    private String openTrackedRepair(RunKey incident, String repairBranch, String title,
            String body, Map<String, String> updatedFiles) {
        String pullRequest = repairGateway.openRepairPullRequest(
                incident.repository(), baseBranch, repairBranch, title, body, updatedFiles);
        repairPullRequests.put(incident, pullRequest);
        return pullRequest;
    }

    private Optional<String> findRepairRun(RunKey incident, String repairPullRequest) {
        return repairGateway.findMergedCommit(incident.repository(), repairPullRequest)
                .flatMap(commit -> gitHubClient.findRepairRun(
                        incident.repository(), incident.runId(), baseBranch, commit))
                .filter(runId -> !runId.equals(incident.runId()));
    }

    private ActionOutcome recordFollowUp(RunKey incident, String observedRun,
            GitHubActionsClient.RunAttemptStatus snapshot) {
        String description = "Follow-up run " + observedRun + " attempt " + snapshot.runAttempt();
        ActionOutcome outcome;
        if ("success".equalsIgnoreCase(snapshot.conclusion())) {
            outcome = new ActionOutcome(incident, "FOLLOW_UP", new Action.Suggest("Follow-up run succeeded"),
                    RunStatus.RESOLVED, description + " completed with conclusion=success", Instant.now());
            repository.record(outcome);
        } else {
            outcome = recordEscalation(incident, "FOLLOW_UP",
                    description + " did not succeed (conclusion=" + snapshot.conclusion() + ")");
        }
        expectedFollowUpAttempt.remove(incident);
        repairPullRequests.remove(incident);
        return outcome;
    }

    private static boolean isPendingConclusion(String conclusion) {
        return "in_progress".equalsIgnoreCase(conclusion)
                || "queued".equalsIgnoreCase(conclusion)
                || "waiting".equalsIgnoreCase(conclusion)
                || "pending".equalsIgnoreCase(conclusion);
    }

    private ActionOutcome executeRetry(FailureEvent event, Decision decision, RunKey runKey, Action.Retry retry) {
        if (event.attempts() >= maxRetries) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Retry cap reached (" + event.attempts() + "/" + maxRetries + "); escalating to developer");
        }
        try {
            sleeper.sleepSeconds(retry.delaySeconds());
            int liveAttempts = gitHubClient.fetchRunAttemptStatus(event.repository(), event.runId()).runAttempt() - 1;
            if (liveAttempts >= maxRetries) {
                return escalationOutcome(runKey, decision.ruleName(), "Live retry cap reached (" + liveAttempts
                        + "/" + maxRetries + "); escalating to developer");
            }
            gitHubClient.rerunFailedJobs(event.repository(), event.runId());
            expectedFollowUpAttempt.put(runKey, liveAttempts + 2);
            return new ActionOutcome(
                    runKey,
                    decision.ruleName(),
                    retry,
                    RunStatus.RETRY_REQUESTED,
                    "Requested bounded retry (delay=" + retry.delaySeconds() + "s, attempt=" + (liveAttempts + 1) + ")",
                    Instant.now());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Retry wait interrupted before requesting rerun");
        } catch (GitHubAdapterException ex) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "GitHub retry request failed: " + ex.getMessage());
        }
    }

    private ActionOutcome executeRepair(FailureEvent event, Decision decision, RunKey runKey, Action.ProposeFix proposeFix) {
        AllowlistedFixer fixer = allowlistedFixers.get(proposeFix.fixerName());
        if (fixer == null) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Rejected non-allowlisted fixer: " + proposeFix.fixerName());
        }

        FixProposal proposal;
        try {
            proposal = fixer.prepareFix(event, candidateFilesSupplier.get());
        } catch (RuntimeException ex) {
            return escalationOutcome(runKey, decision.ruleName(), "Repair preparation failed: " + ex.getMessage());
        }
        if (proposal.updatedFiles().isEmpty()) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Fixer " + fixer.name() + " produced no deterministic file updates; escalating");
        }

        FixValidator.ValidationResult validation = fixValidator.validate(proposal);
        if (!validation.passed()) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Repair validation failed for " + fixer.name() + ": " + validation.message());
        }

        String repairBranch = "shipsafe/fix-" + fixer.name().replace('_', '-') + "-" + event.runId();
        String title = "ShipSafe: apply " + fixer.name() + " for run " + event.runId();
        String body = "Matched rule: `" + decision.ruleName() + "`\n\n"
                + proposal.summary() + "\n\n"
                + "Validation: " + validation.message();
        try {
            String prUrl = openTrackedRepair(
                    runKey,
                    repairBranch,
                    title,
                    body,
                    proposal.updatedFiles());
            return new ActionOutcome(
                    runKey,
                    decision.ruleName(),
                    proposeFix,
                    RunStatus.REPAIR_PROPOSED,
                    "Opened validated repair PR on branch " + repairBranch + ": " + prUrl,
                    Instant.now());
        } catch (RuntimeException ex) {
            return escalationOutcome(
                    runKey,
                    decision.ruleName(),
                    "Failed to open repair PR: " + ex.getMessage());
        }
    }

    private ActionOutcome recordEscalation(RunKey runKey, String ruleName, String summary) {
        ActionOutcome outcome = escalationOutcome(runKey, ruleName, summary);
        repository.record(outcome);
        return outcome;
    }

    private static ActionOutcome escalationOutcome(RunKey runKey, String ruleName, String summary) {
        return new ActionOutcome(
                runKey,
                ruleName,
                new Action.Escalate(summary),
                RunStatus.ESCALATED,
                summary,
                Instant.now());
    }
}
