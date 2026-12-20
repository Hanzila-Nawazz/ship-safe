# D1 bug report - worker pool double-claim suppresses first action

Aryan's bug-fix sprint entry. The defect was reproduced on `681cb66`, the pushed C2 baseline commit. The fix and regression test are on `bugfix/operations-action-claim`.

## Impact and failing input

When `IncidentWorkerPool` (B8) dispatches an event to `GuardedActionExecutor::execute` (C2) over the shared `RunStateRepository`, the first valid retry or repair action is silently suppressed and recorded as an escalation (`"Duplicate action suppressed for key retry:attempt-0"`).

## Reproduce and localize

Check out `681cb66` in a separate worktree and copy only the updated [GuardedActionExecutorTest.java](../../src/test/java/edu/nust/seecs/shipsafe/execution/GuardedActionExecutorTest.java) into its original path. Run the single regression test:

```powershell
.\mvnw.cmd -DargLine=-ea '-Dtest=GuardedActionExecutorTest#workerPoolWithGuardedExecutorDoesNotSuppressFirstClaimedAction' test
```

On `681cb66`, the test fails with:

```text
GuardedActionExecutorTest.workerPoolWithGuardedExecutorDoesNotSuppressFirstClaimedAction:285
First claimed retry must execute once instead of being suppressed ==> expected: <1> but was: <0>
Tests run: 1, Failures: 1, Errors: 0, Skipped: 0
```

Localization showed that `IncidentWorkerPool.processSingle` calls `repository.claim(runKey, actionKey)` before invoking `actionHandler.handle(event, decision)`. When `GuardedActionExecutor.execute` runs as that handler, it called `repository.claim(runKey, actionKey)` a second time on the same `(runKey, actionKey)`, received `false`, and escalated the first execution as a duplicate.

## Fix and verification

[IncidentWorkerPool.java](../../src/main/java/edu/nust/seecs/shipsafe/concurrency/IncidentWorkerPool.java) now tracks the current worker thread's active claim in a `ThreadLocal` (`ACTIVE_WORKER_CLAIM`, cleared in a `finally` block) and exposes `holdsActiveClaim(RunKey, String)`. [GuardedActionExecutor.java](../../src/main/java/edu/nust/seecs/shipsafe/execution/GuardedActionExecutor.java) skips the redundant `claim` only when the calling worker thread already holds that exact active claim, while still enforcing `repository.claim` for standalone calls and duplicate events.

After the fix, `workerPoolWithGuardedExecutorDoesNotSuppressFirstClaimedAction` passes (`reruns == 1`, `RunStatus.RETRY_REQUESTED`), and the full clean Maven suite passes with assertions enabled (`-DargLine=-ea`).
