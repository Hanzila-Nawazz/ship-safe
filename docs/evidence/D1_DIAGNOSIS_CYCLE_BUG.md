# D1 bug report: Cycle-dependent diagnosis results

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A cycle a -> b -> a hid a reachable failed job c; downstream failed job d was incorrectly reported as a root cause.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   DiagnosisPolicyRegressionTest.cycleMemoizationDoesNotInventDownstreamRootCause:25 expected: <[c]> but was: <[c, d]>
```

WorkflowGraph cached results from paths cut short by a cycle and reused them in other paths.

## Fix and verification

The first fix avoided caching any cycle-dependent result, which caused exponential repetition on layered cyclic graphs. The final search caches traversal states by job and remaining depth and independently caches bounded failure reachability. Active ancestors still signal cycles. The 60-layer regression completes within two seconds, returns no candidates and reports a cycle. The previous cycle and depth regressions still pass. See [new baseline failures](runs/baseline-final-regressions.txt).

Regression tests: [DiagnosisRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/diagnosis/DiagnosisRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=DiagnosisRegressionTest' test
```

The focused regression tests pass with assertions enabled.
