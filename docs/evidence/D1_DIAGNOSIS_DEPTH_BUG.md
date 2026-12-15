# D1 bug report — a longer dependency route hides a known failure

Hanzila's bug-fix sprint entry. The defect was reproduced on `3600a36`, the pushed C3 commit. The affected search was introduced by B7 in `1dd1445`. The fix and regression are on `bugfix/policy-diagnosis-depth`.

## Impact and failing input

ShipSafe can report no failed upstream candidate even when the starting job has a short dependency path to one. This happens when a longer path is visited first and hits the search's 128-job depth limit. The test fixture uses two routes to the same job:

```text
deploy → chain-0 → … → chain-125 → shared → build (failed)
deploy → shared → build (failed)
```

The first route reaches the limit before visiting `build`. The second fits within the limit. Because the search visits dependencies in job ID order, the longer route is explored first. The regression covers cases where `shared` was skipped and where it failed.

## Reproduce and localize

Open the baseline in a separate checkout and copy only the updated [WorkflowGraphTest.java](../../src/test/java/edu/nust/seecs/shipsafe/diagnosis/WorkflowGraphTest.java) into its original path. Leave the baseline implementation in place. Run this single test from that checkout:

```powershell
.\mvnw.cmd -DargLine=-ea '-Dtest=WorkflowGraphTest#revisitsSharedPrerequisiteAfterLongerPathHitsTheDepthLimit' test
```

The test raised this runtime assertion on `3600a36`:

```text
candidate with shared prerequisite SKIPPED ==> expected:
<[Candidate[jobId=build, path=[deploy, shared, build]]]> but was: <[]>
Tests run: 1, Failures: 1, Errors: 0, Skipped: 0
```

The empty result localized the failure to the dependency search. At the depth limit, the old search returned `false` and recorded the limit issue. As recursion returned through `shared`, it cached `false` by job ID alone. When the short route reached `shared`, that cache hit bypassed its prerequisites even though the search could now reach `build`.

## Fix and verification

[WorkflowGraph.java](../../src/main/java/edu/nust/seecs/shipsafe/diagnosis/WorkflowGraph.java) now records whether a cached result was cut short and how much depth was available for that visit. A complete result can be reused. A depth-limited result is reused only at the same or a smaller depth budget. The shorter route can therefore search `shared` again. A failed job whose own branch was cut short is held back as a root candidate until its prerequisites can be checked.

The same regression now finds `build` through `deploy → shared → build`, preserves the depth-limit diagnostic for the long route, and reports the diagnosis as incomplete. The suite also retains the test for a single path exceeding the limit. Ten diagnosis tests passed. The full clean Maven build with assertions enabled passed 40 tests and skipped the two opt-in model checks.

This report is one of the CEP's two required bug-fix entries. Aryan's second entry remains outstanding.
