# D1 bug report: Runner diagnostic classification

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A passed Spotless task hid a compilation error. Zero high-severity advisory items looked like a vulnerability. Maven syntax diagnostics, Surefire errors and timestamped javac errors were missed. Echoed environment text and explicit false flaky markers could trigger retry rules.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   ClassificationRegressionTest.falseFlakyMarkerDoesNotAuthorizeRetry:42 expected: <test_failure> but was: <flaky_test>
[ERROR]   ClassificationRegressionTest.ignoresCopiedEnvironmentHeader:23 expected: <unknown> but was: <network_timeout>
[ERROR]   ClassificationRegressionTest.ignoresZeroAdvisories:75 expected: <unknown> but was: <dependency_vulnerability>
[ERROR]   ClassificationRegressionTest.recognizesMavenCompileErrorAfterPassingFormatCheck:67 expected: <compilation_error> but was: <format_violation>
[ERROR]   ClassificationRegressionTest.recognizesSurefireTestErrors:35 expected: <test_failure> but was: <unknown>
[ERROR]   ClassificationRegressionTest.recognizesTimestampedJavacSyntaxError:29 expected: <compilation_error> but was: <unknown>
```

Additional independent baseline assertions are preserved in [baseline-cli-maven.txt](runs/baseline-cli-maven.txt).

LogClassifier matched task names without failure markers, matched severity phrases without considering counts, lacked Maven and Surefire error patterns, anchored javac only at the start of the raw line, and stopped skipping script headers too soon.

## Fix and verification

Require a failed Spotless check marker, ignore severity matches with any zero count while preserving the evidence and matching positive counts, recognize Maven source positions and nonzero test errors, allow runner timestamps, skip the complete copied header and require affirmative flaky markers.

Regression tests: [ClassificationRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/github/ClassificationRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=ClassificationRegressionTest' test
```

The focused regression tests pass with assertions enabled.
