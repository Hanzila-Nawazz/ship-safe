# D1 bug report: Duplicate actions, retry caps and follow-up

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A duplicate retry overwrote RETRY_REQUESTED. Competing follow-up callers appended two terminal records. A stale event bypassed the live retry cap, and a candidate file supplier exception escaped after claiming the incident.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   ExecutionRegressionTest.competingFollowUpCallsRecordCompletionOnlyOnce:85 expected: <1> but was: <2>
[ERROR]   ExecutionRegressionTest.duplicateDoesNotOverwritePendingRetryStatus:52 expected: <RETRY_REQUESTED> but was: <ESCALATED>
[ERROR]   ExecutionRegressionTest.repairPreparationFailureProducesEscalation:116 Unexpected exception thrown: java.lang.IllegalStateException: Could not read candidate files
[ERROR]   ExecutionRegressionTest.staleEventCannotExceedLiveRetryCap:40 The actual run already has two previous retries ==> expected: <0> but was: <1>
```

GuardedActionExecutor recorded an escalation on failed claim; terminal follow-up used separate read and record calls without serialization. Retry used only event.attempts(), and preparation was outside exception handling.

## Fix and verification

Leave repository state untouched when claim fails. Serialize follow-up verification using one lock per run key. Consult the live attempt cap before rerun, and expect the next attempt after the live attempt. Convert preparation failures to escalations. The stale attempt test and independent-run polling test reproduce the remaining defects in the [new baseline](runs/baseline-final-regressions.txt) and pass after the fix.

Regression tests: [ExecutionRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/execution/ExecutionRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=ExecutionRegressionTest' test
```

The focused regression tests pass with assertions enabled.
