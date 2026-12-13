package edu.nust.seecs.shipsafe.diagnosis;

import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.FAILED;
import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.SKIPPED;
import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.SUCCEEDED;
import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.UNKNOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Candidate;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Issue;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.IssueKind;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Job;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkflowGraphTest {
    @Test
    void isolatedFailurePointsToItself() {
        var result = graph(job("build", FAILED)).findRootCause("build");
        assertEquals(List.of(new Candidate("build", List.of("build"))), result.candidates());
        assertTrue(result.complete());
    }

    @Test
    void tracesThroughSkippedJobsToTheUpstreamFailure() {
        var result = graph(job("deploy", SKIPPED, "test"), job("test", SKIPPED, "build"),
                job("build", FAILED)).findRootCause("deploy");
        assertEquals(List.of(new Candidate("build", List.of("deploy", "test", "build"))),
                result.candidates());
        assertTrue(result.complete());
    }

    @Test
    void returnsIndependentFailuresInStableOrder() {
        var result = graph(job("deploy", FAILED, "test", "lint"),
                job("test", FAILED), job("lint", FAILED)).findRootCause("deploy");
        assertEquals(List.of(new Candidate("lint", List.of("deploy", "lint")),
                new Candidate("test", List.of("deploy", "test"))), result.candidates());
        assertTrue(result.complete());
    }

    @Test
    void countsASharedFailedPrerequisiteOnce() {
        var result = graph(job("deploy", SKIPPED, "test", "lint"),
                job("test", SKIPPED, "build"), job("lint", SKIPPED, "build"),
                job("build", FAILED)).findRootCause("deploy");
        assertEquals(List.of(new Candidate("build", List.of("deploy", "lint", "build"))),
                result.candidates());
        assertTrue(result.complete());
    }

    @Test
    void stopsAtSuccessAndDoesNotTreatSkippedJobsAsFailures() {
        var graph = graph(job("deploy", SKIPPED, "test"),
                job("test", SUCCEEDED, "build"), job("build", FAILED));
        var result = graph.findRootCause("deploy");
        assertTrue(result.candidates().isEmpty());
        assertTrue(result.complete());
    }

    @Test
    void preservesKnownFailureAndFlagsMissingAndUnknownJobs() {
        var graph = graph(job("deploy", SKIPPED, "build", "lint", "test"),
                job("build", FAILED), job("test", UNKNOWN));
        var result = graph.findRootCause("deploy");
        assertEquals(List.of(new Candidate("build", List.of("deploy", "build"))),
                result.candidates());
        assertEquals(List.of(new Issue(IssueKind.MISSING_JOB, "lint"),
                new Issue(IssueKind.UNKNOWN_OUTCOME, "test")), result.issues());
        assertFalse(result.complete());
        assertEquals(List.of(new Issue(IssueKind.MISSING_JOB, "missing")),
                graph.findRootCause("missing").issues());
    }

    @Test
    void reportsCycleWithoutLosingAnIndependentFailure() {
        var result = graph(job("deploy", SKIPPED, "cycle-a", "test"),
                job("cycle-a", SKIPPED, "cycle-b"), job("cycle-b", FAILED, "cycle-a"),
                job("test", FAILED)).findRootCause("deploy");
        assertEquals(List.of(new Issue(IssueKind.CYCLE, "cycle-a")), result.issues());
        assertEquals(List.of(new Candidate("test", List.of("deploy", "test"))),
                result.candidates());
        assertFalse(result.complete());
    }

    @Test
    void boundsRecursionAndDoesNotInventAJobBeyondTheLimit() {
        List<Job> jobs = new ArrayList<>();
        for (int i = 0; i < 128; i++) {
            jobs.add(job("job-" + i, SKIPPED, "job-" + (i + 1)));
        }
        jobs.add(job("job-128", FAILED));
        var graph = new WorkflowGraph(jobs);

        var capped = graph.findRootCause("job-0");
        assertEquals(List.of(new Issue(IssueKind.DEPTH_LIMIT, "job-128")), capped.issues());
        assertTrue(capped.candidates().isEmpty());
        assertFalse(capped.complete());
        assertEquals("job-128", graph.findRootCause("job-1").candidates().get(0).jobId());
        assertTrue(graph.findRootCause("job-1").complete());
    }

    @Test
    void revisitsSharedPrerequisiteAfterLongerPathHitsTheDepthLimit() {
        for (Outcome sharedOutcome : List.of(SKIPPED, FAILED)) {
            List<Job> jobs = new ArrayList<>();
            jobs.add(job("deploy", SKIPPED, "chain-0", "shared"));
            for (int i = 0; i < 126; i++) {
                String next = i == 125 ? "shared" : "chain-" + (i + 1);
                jobs.add(job("chain-" + i, SKIPPED, next));
            }
            jobs.add(job("shared", sharedOutcome, "build"));
            jobs.add(job("build", FAILED));

            var result = new WorkflowGraph(jobs).findRootCause("deploy");

            assertEquals(List.of(new Candidate("build", List.of("deploy", "shared", "build"))),
                    result.candidates(), "candidate with shared prerequisite " + sharedOutcome);
            assertEquals(List.of(new Issue(IssueKind.DEPTH_LIMIT, "build")), result.issues());
            assertFalse(result.complete(), "the long branch was still truncated");
        }
    }

    @Test
    void ownsItsInputsAndReturnsImmutableEvidence() {
        var prerequisites = new ArrayList<>(List.of("build"));
        var jobs = new ArrayList<>(List.of(new Job("deploy", SKIPPED, prerequisites),
                job("build", FAILED)));
        var graph = new WorkflowGraph(jobs);
        prerequisites.clear();
        jobs.clear();

        var result = graph.findRootCause("deploy");
        assertEquals(List.of("deploy", "build"), result.candidates().get(0).path());
        assertThrows(UnsupportedOperationException.class, () -> result.candidates().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.candidates().get(0).path().clear());
        assertThrows(IllegalArgumentException.class, () -> graph(job("duplicate", FAILED),
                job("duplicate", SKIPPED)));
    }

    private static Job job(String id, Outcome outcome, String... prerequisites) {
        return new Job(id, outcome, List.of(prerequisites));
    }

    private static WorkflowGraph graph(Job... jobs) {
        return new WorkflowGraph(List.of(jobs));
    }
}
