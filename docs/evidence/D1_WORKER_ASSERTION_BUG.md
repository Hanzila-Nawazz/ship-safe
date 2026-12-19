# D1 bug report: Worker assertions

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A single worker stopped after an engine assertion, leaving the handler assertion and a valid event queued. Error count stayed zero.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   AdviceWorkerRegressionTest.assertionFailureDoesNotKillWorker:69 expected: <2> but was: <0>
```

IncidentWorkerPool caught RuntimeException, but AssertionError is an Error; the submitted task terminated without an audit outcome.

## Fix and verification

Catch AssertionError alongside RuntimeException at the per-event processing boundary, increment errors and record a sanitized escalation, then continue processing.

Regression tests: [WorkerRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/concurrency/WorkerRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=WorkerRegressionTest' test
```

The focused regression tests pass with assertions enabled.
