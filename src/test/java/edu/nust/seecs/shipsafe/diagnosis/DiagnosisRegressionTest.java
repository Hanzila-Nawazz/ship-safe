package edu.nust.seecs.shipsafe.diagnosis;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class DiagnosisRegressionTest {
    @Test
    void cycleMemoizationDoesNotInventDownstreamRootCause() {
        var graph = new WorkflowGraph(List.of(
                new WorkflowGraph.Job("root", SKIPPED, List.of("a", "d")),
                new WorkflowGraph.Job("a", SKIPPED, List.of("b", "c")),
                new WorkflowGraph.Job("b", SKIPPED, List.of("a")),
                new WorkflowGraph.Job("c", FAILED, List.of()),
                new WorkflowGraph.Job("d", FAILED, List.of("b"))));
        var result = graph.findRootCause("root");
        assertFalse(result.complete());
        assertEquals(List.of("c"), result.candidates().stream().map(WorkflowGraph.Candidate::jobId).toList());
    }

    @Test
    void layeredCycleFinishesWithoutEnumeratingPaths() {
        var jobs = new ArrayList<WorkflowGraph.Job>();
        for (int i = 0; i < 60; i++) {
            var next = i == 59 ? List.of("a0") : List.of("a" + (i + 1), "b" + (i + 1));
            jobs.add(new WorkflowGraph.Job("a" + i, FAILED, next));
            jobs.add(new WorkflowGraph.Job("b" + i, FAILED, next));
        }
        var graph = new WorkflowGraph(jobs);
        var result = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> graph.findRootCause("a0"));
        assertTrue(result.candidates().isEmpty());
        assertTrue(result.issues().contains(new WorkflowGraph.Issue(WorkflowGraph.IssueKind.CYCLE, "a0")));
    }
}
