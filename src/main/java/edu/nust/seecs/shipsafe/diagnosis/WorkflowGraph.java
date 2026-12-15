package edu.nust.seecs.shipsafe.diagnosis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * An immutable view of the job results and dependencies for one workflow run.
 *
 * <p>Abstraction function: each entry represents one job in the run, and its
 * prerequisites are the outgoing links to earlier jobs.
 * Representation invariant: the map is unmodifiable, every key is its job's ID,
 * and the jobs and their prerequisite lists are immutable. References to absent
 * jobs are allowed so the search can diagnose incomplete input.
 */
public final class WorkflowGraph {
    private static final int MAX_PATH_JOBS = 128;

    private final Map<String, Job> jobsById;

    /**
     * Copies the jobs into a graph keyed by their unique IDs.
     *
     * @param jobs job snapshots from one workflow run
     * @throws IllegalArgumentException if the list is null, contains null, or repeats a job ID
     * @implNote Precondition: all provided jobs belong to one workflow run.
     * Postcondition: later edits to the supplied list cannot change the graph.
     */
    public WorkflowGraph(List<Job> jobs) {
        if (jobs == null) {
            throw new IllegalArgumentException("jobs must not be null");
        }
        Map<String, Job> index = new HashMap<>();
        for (Job job : jobs) {
            if (job == null) {
                throw new IllegalArgumentException("jobs must not contain null");
            }
            if (index.putIfAbsent(job.id(), job) != null) {
                throw new IllegalArgumentException("duplicate job ID: " + job.id());
            }
        }
        jobsById = Map.copyOf(index);
        assert checkRep();
    }

    /**
     * Finds upstream failed job candidates and the paths that explain them.
     *
     * @param jobId ID of the job under investigation
     * @return candidates ordered by job ID and any issues seen while tracing dependencies
     * @throws IllegalArgumentException if jobId is null or blank
     * @implNote Precondition: the graph describes one workflow run.
     * Postcondition: the graph is unchanged and the result records incomplete branches.
     */
    public Diagnosis findRootCause(String jobId) {
        assert checkRep();
        requireId(jobId);
        Search search = new Search();
        search.trace(jobId);
        Diagnosis result = new Diagnosis(List.copyOf(search.candidates.values()), List.copyOf(search.issues));
        assert checkRep();
        return result;
    }

    private boolean checkRep() {
        return jobsById != null && jobsById.entrySet().stream()
                .allMatch(entry -> entry.getValue() != null && entry.getKey().equals(entry.getValue().id()));
    }

    /** Outcome as supplied by the caller for this workflow run. */
    public enum Outcome {
        SUCCEEDED, FAILED, SKIPPED, UNKNOWN
    }

    /**
     * A job snapshot.
     *
     * @param id unique ID within one workflow run
     * @param outcome reported job outcome
     * @param prerequisites IDs of jobs that this job depends on
     */
    public record Job(String id, Outcome outcome, List<String> prerequisites) {
        /**
         * Validates identifiers and stores a sorted, immutable dependency list.
         *
         * @throws IllegalArgumentException if an ID is blank or required data is null
         * @implNote Precondition: identifiers refer to jobs within the same run.
         * Postcondition: the dependency list cannot be modified through the caller's list.
         */
        public Job {
            requireId(id);
            if (outcome == null || prerequisites == null) {
                throw new IllegalArgumentException("job outcome and prerequisites are required");
            }
            prerequisites.forEach(WorkflowGraph::requireId);
            prerequisites = prerequisites.stream().distinct().sorted().toList();
        }
    }

    /**
     * A failed job to investigate.
     *
     * @param jobId ID of the failed job
     * @param path IDs from the starting job to this candidate, inclusive
     */
    public record Candidate(String jobId, List<String> path) {
        /** Copies the supplied path into an immutable list. */
        public Candidate {
            path = List.copyOf(path);
        }
    }

    /** Reasons why the search could not finish tracing a branch. */
    public enum IssueKind {
        MISSING_JOB, UNKNOWN_OUTCOME, CYCLE, DEPTH_LIMIT
    }

    /**
     * A gap seen during the search.
     *
     * @param kind reason the branch stopped
     * @param jobId ID at which the gap was detected
     */
    public record Issue(IssueKind kind, String jobId) { }

    /**
     * Candidate failed jobs and any reason the diagnosis is incomplete.
     *
     * @param candidates failed jobs and their dependency paths
     * @param issues gaps encountered during the search
     */
    public record Diagnosis(List<Candidate> candidates, List<Issue> issues) {
        /** Copies both supplied lists into immutable lists. */
        public Diagnosis {
            candidates = List.copyOf(candidates);
            issues = List.copyOf(issues);
        }

        /**
         * Reports whether all relevant branches could be evaluated.
         *
         * @return true if there are no recorded issues, even if no job failed
         * @implNote Postcondition: the diagnosis is unchanged.
         */
        public boolean complete() {
            return issues.isEmpty();
        }
    }

    private static void requireId(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("job ID must not be blank");
        }
    }

    private final class Search {
        private final List<String> path = new ArrayList<>();
        private final Set<String> active = new HashSet<>();
        private final Set<String> cycleJobs = new HashSet<>();
        private final Map<String, Boolean> explored = new HashMap<>();
        private final Map<String, Candidate> candidates = new TreeMap<>();
        private final Set<Issue> issues = new LinkedHashSet<>();

        // Reports whether this branch contains an observed failed job.
        private boolean trace(String jobId) {
            Job job = jobsById.get(jobId);
            if (active.contains(jobId)) {
                issues.add(new Issue(IssueKind.CYCLE, jobId));
                cycleJobs.addAll(path.subList(path.indexOf(jobId), path.size()));
                return job.outcome() == Outcome.FAILED;
            }
            Boolean previous = explored.get(jobId);
            if (previous != null) {
                return previous;
            }
            if (job == null) {
                issues.add(new Issue(IssueKind.MISSING_JOB, jobId));
                return false;
            }
            if (job.outcome() == Outcome.UNKNOWN) {
                issues.add(new Issue(IssueKind.UNKNOWN_OUTCOME, jobId));
                return false;
            }
            if (job.outcome() == Outcome.SUCCEEDED) {
                return false;
            }
            if (path.size() >= MAX_PATH_JOBS) {
                issues.add(new Issue(IssueKind.DEPTH_LIMIT, jobId));
                return false;
            }

            path.add(jobId);
            active.add(jobId);
            boolean upstreamFailed = false;
            for (String prerequisite : job.prerequisites()) {
                if (trace(prerequisite)) {
                    upstreamFailed = true;
                }
            }
            boolean thisJobFailed = job.outcome() == Outcome.FAILED;
            if (thisJobFailed && !upstreamFailed && !cycleJobs.contains(jobId)) {
                candidates.put(jobId, new Candidate(jobId, path));
            }
            active.remove(jobId);
            path.remove(path.size() - 1);
            boolean hasFailure = thisJobFailed || upstreamFailed;
            explored.put(jobId, hasFailure);
            return hasFailure;
        }
    }
}
