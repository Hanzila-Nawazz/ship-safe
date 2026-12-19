# B7 workflow failure tracing

B7 merged through PR #6. It helps a developer find the job to investigate when a failure or skip is reported downstream. B6 applies the policy once the relevant failure has been identified.

## Example

```mermaid
flowchart LR
    deploy["deploy · skipped"] -->|needs| test["test · skipped"]
    test -->|needs| build["build · failed"]
```

Starting from `deploy`, B7 follows the dependency links through `test` and reaches `build`. It returns `build` as the likely starting point and shows the path it followed. “Upstream” means a job earlier in the dependency chain. This order comes from the dependency links rather than job timestamps.

GitHub Actions uses `needs` to declare job dependencies. Job conditions can change what runs after a failure. The dependency path and job results provide evidence for where to investigate. The identified job's logs still explain what failed inside the job. [GitHub Actions workflow syntax for job dependencies](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idneeds)

## Implementation

1. `WorkflowGraph` stores an immutable snapshot of a workflow run. Each job has an ID, an outcome, and the IDs of its prerequisites. C1 will collect this data for GitHub Actions.
2. Starting at the job under investigation, the same search runs for each dependency of a failed or skipped job. This is **recursion**. A successful job ends that branch. A failed job with no upstream failure found is a candidate unless it is part of a detected cycle.
3. The current path identifies a cycle. Traversal states keyed by job and remaining depth prevent repeated expansion. Independent bounded reachability checks prevent a cycle-cut traversal from hiding a failed prerequisite. Missing job records and unknown outcomes are recorded as issues. The search stops a branch after 128 failed or skipped jobs on its active path and records the next job as a depth issue.
4. The result sorts candidates by job ID and retains the first path found for each candidate. Dependencies are visited in job ID order for repeatable results. An issue marks the diagnosis incomplete even when another branch leads to a known failure.
5. During integration, ShipSafe can use a candidate's logs to build the structured failure that B6 evaluates. Ambiguous diagnoses and incomplete evidence should go to a developer before the diagnosis is used to choose a job for an automated action.

The [D1 diagnosis fix](../evidence/D1_DIAGNOSIS_DEPTH_BUG.md) lets a shorter route revisit a shared job when an earlier visit was cut short by the depth limit. The result preserves the issue from the longer route and can now identify the candidate through the shorter one.

## Termination and complexity

Both recursive searches stop at a successful, unknown or missing job or at zero remaining depth. The evidence traversal also stops at an active ancestor or a previously expanded state. Failure reachability stops immediately at a failed job or a cached result. Each recursive edge decreases the remaining depth by one from 128, proving termination.

For V jobs, E prerequisite links and depth bound D = 128, the two caches store O(DV) entries. Each state expands at most once, so edge traversal takes O(D(V+E)) work. Cycle-path marking costs at most O(D²E), and candidate path copies and sorting cost O(DV + V log V). The traversal keeps representative paths for each depth state, so it avoids enumerating exponentially many paths. Reachability is evaluated independently of active ancestors, since any walk to a failed job has a simple path no longer than that walk. Missing, unknown, cycle and depth issues make the result incomplete. The 60-layer cycle test uses a two-second preemptive timeout.

## Verification

The final suite has 119 tests, including eleven diagnosis tests. Run from the repository root.

```powershell
.\mvnw.cmd -DargLine=-ea clean test
```

| Input | Expected result |
| --- | --- |
| One failed job with no dependencies | The failed job is the sole candidate. |
| `deploy` skipped, `test` skipped, `build` failed | Candidate is `build`, with the dependency path from `deploy`. |
| Two independent failed prerequisites | Both are reported in stable order. |
| Two branches share a failed prerequisite | The shared job is reported once. |
| A dependency succeeded | That dependency ends the search on that branch. |
| A skipped job has no observed upstream failure | The search reports no candidate. |
| The starting job or a prerequisite record is missing | The result identifies the gap and marks the diagnosis incomplete. |
| The workflow data contains a cycle | The search terminates and reports an incomplete diagnosis. |
| The dependency chain exceeds the search limit | The search stops safely and reports an incomplete diagnosis. |
| Caller edits the original lists or a returned path | The graph and diagnosis retain their original contents. |

The current three [GitHub Actions demo logs](../../src/test/resources/github-actions/demo-failures/README.md) came from independent jobs. They are evidence for failure recognition in C1. B7 starts with small in-memory job graphs. A later live demo can add a dependent job that is skipped when its prerequisite fails.
