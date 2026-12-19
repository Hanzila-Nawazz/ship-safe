package edu.nust.seecs.shipsafe.github;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class StubActionsClient implements GitHubActionsClient {
    public final AtomicInteger reruns = new AtomicInteger();
    public volatile RunAttemptStatus snapshot = new RunAttemptStatus(1, "completed", "failure");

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
        reruns.incrementAndGet();
    }

    @Override
    public String fetchRunConclusion(String repository, String runId) {
        return snapshot.conclusion();
    }

    @Override
    public RunAttemptStatus fetchRunAttemptStatus(String repository, String runId) {
        return snapshot;
    }
}
