# D1 bug report: Optional provider failures and JSON integrity

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

Runtime exceptions escaped advice processing and JSON containing two consecutive objects was accepted.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   AdviceWorkerRegressionTest.optionalProviderRuntimeErrorPreservesPolicyDecision:25 Unexpected exception thrown: java.lang.IllegalStateException: Provider internal error
[ERROR]   HttpRegressionTest.rejectsAdviceWithTrailingJsonObject:123 Expected java.io.IOException to be thrown, but nothing was thrown.
```

IncidentAdviser caught checked failures only. AdviceJson used a reader that accepted trailing content.

## Fix and verification

Treat provider runtime failures as unavailable advice while preserving the policy decision. Enable trailing-token rejection for recommendation parsing.

Regression tests: [AdviserRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/advice/AdviserRegressionTest.java), [AdviceJsonRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/advice/AdviceJsonRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=AdviserRegressionTest,AdviceJsonRegressionTest' test
```

The focused regression tests pass with assertions enabled.
