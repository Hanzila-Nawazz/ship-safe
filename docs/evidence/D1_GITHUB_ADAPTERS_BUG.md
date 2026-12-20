# D1 bug report: GitHub adapter boundaries

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A 422 branch creation response permitted writes on an existing branch, a path with spaces produced an invalid URI, pagination hid job 101, a redirect was accepted as rerun success, and auto selected a successful job named auto. A saved fixture could escape its directory.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   ClassificationRegressionTest.autoChoosesFailedJobEvenWhenSuccessfulJobIsNamedAuto:61 expected: <test> but was: <auto>
[ERROR]   HttpRegressionTest.encodesSpacesInRepairFilePath:102 Unexpected exception thrown: java.lang.IllegalArgumentException: Illegal character in path at index 60: https://api.example.invalid/repos/owner/repo/contents/source files/Sample.java?ref=shipsafe/fix-42
[ERROR]   HttpRegressionTest.listsJobsBeyondFirstHundred:42 expected: <101> but was: <100>
[ERROR]   HttpRegressionTest.rejectedBranchCreationMustNotAllowFileWrites:74 Multiple Failures (2 failures)
	org.opentest4j.AssertionFailedError: Expected edu.nust.seecs.shipsafe.github.GitHubAdapterException to be thrown, but nothing was thrown.
	org.opentest4j.AssertionFailedError: Never commit to an unverified pre-existing repair branch ==> expected: <false> but was: <true>
[ERROR]   HttpRegressionTest.rerunRejectsUnsuccessfulRedirect:51 Expected edu.nust.seecs.shipsafe.github.GitHubAdapterException to be thrown, but nothing was thrown.
[ERROR]   TelemetryRegressionTest.fixtureCannotEscapeDirectory:45 expected: <unknown> but was: <network_timeout>
```

HttpGitHubRepairGateway exempted 422 and concatenated path strings. HttpGitHubActionsClient read a single jobs response and accepted status below 400. Job-name matching preceded auto selection. SavedLogFailureSource did not constrain real paths.

## Fix and verification

Require successful branch creation before file writes, encode path segments, follow same-origin pagination links, require 2xx for reruns, prioritize automatic failed-job selection and constrain real fixture paths to the fixture directory.

Regression tests: [RepairGatewayRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/execution/RepairGatewayRegressionTest.java), [HttpRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/github/HttpRegressionTest.java), [ClassificationRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/github/ClassificationRegressionTest.java), [SavedLogRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/github/SavedLogRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=RepairGatewayRegressionTest,HttpRegressionTest,ClassificationRegressionTest,SavedLogRegressionTest' test
```

The focused regression tests pass with assertions enabled.
