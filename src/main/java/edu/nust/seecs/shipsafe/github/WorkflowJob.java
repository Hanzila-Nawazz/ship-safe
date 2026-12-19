package edu.nust.seecs.shipsafe.github;

import java.util.List;

/**
 * Immutable summary of a GitHub Actions workflow job.
 *
 * @param jobId numeric or synthetic job identifier
 * @param name workflow job name
 * @param status job execution status (e.g., {@code completed})
 * @param conclusion job conclusion (e.g., {@code failure}, {@code success}, {@code skipped})
 * @param runAttempt 1-based GitHub Actions run attempt number
 * @param failedSteps names of failed steps within this job
 */
public record WorkflowJob(
        String jobId,
        String name,
        String status,
        String conclusion,
        int runAttempt,
        List<String> failedSteps) {

    /**
     * Validates and defensively copies job metadata.
     *
     * @param jobId numeric or synthetic job identifier
     * @param name workflow job name
     * @param status job execution status (e.g., {@code completed})
     * @param conclusion job conclusion (e.g., {@code failure}, {@code success}, {@code skipped})
     * @param runAttempt 1-based GitHub Actions run attempt number
     * @param failedSteps names of failed steps within this job
     * @throws IllegalArgumentException if required identifiers are blank or {@code runAttempt < 1}
     * @throws NullPointerException if failed steps contain null
     * @implNote Precondition: identifiers are non-blank, attempt is positive. Postcondition: job metadata is normalized and failed steps immutable.
     */
    public WorkflowJob {
        if (jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("jobId must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (runAttempt < 1) {
            throw new IllegalArgumentException("runAttempt must be at least 1");
        }
        jobId = jobId.strip();
        name = name.strip();
        status = status == null ? "" : status.strip();
        conclusion = conclusion == null ? "" : conclusion.strip();
        failedSteps = failedSteps == null ? List.of() : List.copyOf(failedSteps);
    }

    /**
     * Returns whether this job concluded with a failure.
     *
     * @return {@code true} when {@code conclusion} equals {@code "failure"} (case-insensitive)
     * @implNote Precondition: valid job snapshot. Postcondition: snapshot is unchanged.
     */
    public boolean isFailure() {
        return "failure".equalsIgnoreCase(conclusion);
    }
}
