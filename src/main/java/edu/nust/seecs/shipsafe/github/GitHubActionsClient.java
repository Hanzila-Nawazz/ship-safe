package edu.nust.seecs.shipsafe.github;

import java.util.List;

/**
 * Abstraction over the GitHub Actions REST API for reading workflow jobs,
 * downloading job logs, and triggering bounded retries.
 */
public interface GitHubActionsClient {

    /**
     * Lists jobs for a workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param runId workflow run identifier
     * @return immutable list of workflow jobs
     * @throws GitHubAdapterException if the API returns an error or transport fails
     */
    List<WorkflowJob> listRunJobs(String repository, String runId);

    /**
     * Downloads raw text logs for a specific job.
     *
     * @param repository repository in {@code owner/name} form
     * @param jobId workflow job identifier
     * @return raw job log text
     * @throws GitHubAdapterException if logs are missing, unauthorized, or transport fails
     */
    String fetchJobLog(String repository, String jobId);

    /**
     * Requests a rerun of failed jobs for a workflow run.
     *
     * @param repository repository in {@code owner/name} form
     * @param runId workflow run identifier
     * @throws GitHubAdapterException if the API rejects the rerun or transport fails
     */
    void rerunFailedJobs(String repository, String runId);

    /**
     * Fetches the latest workflow run ID on a branch or repository to observe follow-up outcomes.
     *
     * @param repository repository in {@code owner/name} form
     * @param originalRunId prior run identifier
     * @return conclusion string such as {@code "success"}, {@code "failure"}, or {@code "in_progress"}
     * @throws GitHubAdapterException if the API returns an error or transport fails
     */
    String fetchRunConclusion(String repository, String originalRunId);
}
