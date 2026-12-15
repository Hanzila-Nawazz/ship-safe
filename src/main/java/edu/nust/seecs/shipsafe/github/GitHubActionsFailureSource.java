package edu.nust.seecs.shipsafe.github;

import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.FailureSource;
import edu.nust.seecs.shipsafe.telemetry.LogExcerpt;
import edu.nust.seecs.shipsafe.telemetry.TelemetryNormalizer;

import java.util.List;

/**
 * {@link FailureSource} backed by {@link GitHubActionsClient}.
 *
 * <p>Fetches job metadata and logs, classifies actual runner output via {@link LogClassifier},
 * and normalizes the result into a sanitized {@link FailureEvent}. Missing access,
 * missing logs, or API errors return a conservative {@code unknown} event with
 * diagnostic evidence so the policy engine escalates instead of crashing.
 */
public final class GitHubActionsFailureSource implements FailureSource {

    private final GitHubActionsClient client;

    /**
     * Creates a failure source backed by {@code client}.
     *
     * @param client non-null GitHub Actions client
     * @throws IllegalArgumentException if {@code client} is null
     */
    public GitHubActionsFailureSource(GitHubActionsClient client) {
        if (client == null) {
            throw new IllegalArgumentException("client must not be null");
        }
        this.client = client;
    }

    @Override
    public FailureEvent load(String repository, String runId, String jobId) {
        if (repository == null || repository.isBlank()) {
            throw new IllegalArgumentException("repository must not be blank");
        }
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        if (jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("jobId must not be blank");
        }

        try {
            List<WorkflowJob> jobs = client.listRunJobs(repository, runId);
            WorkflowJob selected = selectJob(jobs, jobId);
            if (selected == null) {
                return TelemetryNormalizer.normalize(
                        repository,
                        runId,
                        jobId,
                        "unknown",
                        "build",
                        0,
                        false,
                        "No matching failed job found in GitHub Actions run " + runId);
            }

            String rawLog = client.fetchJobLog(repository, selected.jobId());
            LogClassifier.Classification classification = LogClassifier.classify(selected.name(), rawLog);
            String evidenceSource = classification.evidenceLines().isBlank() ? rawLog : classification.evidenceLines();
            LogExcerpt excerpt = LogExcerpt.fromText(selected.name(), evidenceSource);
            int priorAttempts = Math.max(0, selected.runAttempt() - 1);

            return TelemetryNormalizer.normalize(
                    repository,
                    runId,
                    selected.name(),
                    classification.kind(),
                    classification.stage(),
                    priorAttempts,
                    classification.knownFlaky(),
                    excerpt);
        } catch (GitHubAdapterException ex) {
            return TelemetryNormalizer.normalize(
                    repository,
                    runId,
                    jobId,
                    "unknown",
                    "build",
                    0,
                    false,
                    "GitHub Actions ingestion failed (HTTP " + ex.statusCode() + "): " + ex.getMessage());
        }
    }

    private static WorkflowJob selectJob(List<WorkflowJob> jobs, String requestedJobId) {
        String target = requestedJobId.strip();
        for (WorkflowJob job : jobs) {
            if (job.jobId().equals(target) || job.name().equalsIgnoreCase(target)) {
                return job;
            }
        }
        if ("auto".equalsIgnoreCase(target)) {
            for (WorkflowJob job : jobs) {
                if (job.isFailure()) {
                    return job;
                }
            }
        }
        return null;
    }
}
