package edu.nust.seecs.shipsafe.github;

import java.util.List;
import java.util.Optional;

/**
 * Abstraction over the GitHub Actions REST API for reading workflow jobs,
 * downloading job logs, and triggering bounded retries.
 */
public interface GitHubActionsClient {

    /**
     * Snapshot of a workflow run's attempt number, status, and conclusion.
     *
     * @param runAttempt 1-based GitHub Actions run attempt number
     * @param status workflow run status (e.g., {@code completed}, {@code in_progress})
     * @param conclusion run conclusion (e.g., {@code success}, {@code failure}, {@code in_progress})
     */
    record RunAttemptStatus(int runAttempt, String status, String conclusion) {
    }

    /**
     * Lists jobs for a workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param runId workflow run identifier
     * @return immutable list of workflow jobs
     * @throws GitHubAdapterException if the API returns an error or transport fails
     * @implNote Precondition: valid repository and run identifiers. Postcondition: returns job snapshots for the run.
     */
    List<WorkflowJob> listRunJobs(String repository, String runId);

    /**
     * Downloads raw text logs for a specific job.
     *
     * @param repository repository in {@code owner/name} form
     * @param jobId workflow job identifier
     * @return raw job log text
     * @throws GitHubAdapterException if logs are missing, unauthorized, or transport fails
     * @implNote Precondition: valid repository and job identifiers. Postcondition: returns the job log.
     */
    String fetchJobLog(String repository, String jobId);

    /**
     * Requests a rerun of failed jobs for a workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param runId workflow run identifier
     * @throws GitHubAdapterException if the API rejects the rerun or transport fails
     * @implNote Precondition: caller has write permission and valid identifiers. Postcondition: rerun request was accepted.
     */
    void rerunFailedJobs(String repository, String runId);

    /**
     * Fetches the conclusion of the specified workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param originalRunId prior run identifier
     * @return conclusion string such as {@code "success"}, {@code "failure"}, or {@code "in_progress"}
     * @throws GitHubAdapterException if the API returns an error or transport fails
     * @implNote Precondition: valid repository and run identifiers. Postcondition: returns observed run conclusion.
     */
    String fetchRunConclusion(String repository, String originalRunId);

    /**
     * Fetches the current attempt number, status, and conclusion for a workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param runId workflow run identifier
     * @return {@link RunAttemptStatus} snapshot
     * @throws GitHubAdapterException if the API returns an error or transport fails
     * @implNote Precondition: valid repository and run identifiers. Postcondition: returns observed attempt status.
     */
    default RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
        String conclusion = fetchRunConclusion(repository, runId);
        return new RunAttemptStatus(1, "completed", conclusion);
    }

    /**
     * Finds the original workflow's push run for a repair merged into the base branch.
     *
     * @param repository repository that owns both runs
     * @param originalRunId run whose workflow should execute again after the repair
     * @param baseBranch target branch of the repair PR
     * @param mergeCommit SHA that reached the base branch
     * @return the matching workflow run ID, or empty while it has not appeared
     * @throws GitHubAdapterException if API query fails
     * @implNote Precondition: valid incident identifiers and merge commit. Postcondition: returns a matching push run if available.
     */
    default Optional<String> findRepairRun(String repository, String originalRunId, String baseBranch,
            String mergeCommit) {
        return Optional.empty();
    }
}
