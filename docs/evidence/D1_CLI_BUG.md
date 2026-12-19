# D1 bug report: Command validation and parsed bootstrap

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

Malformed repository identifiers generated stack traces; an unsupported option exited successfully. A valid policy with a newline after rule was counted as zero.

## Reproduce and localize

Copy CliRegressionTest onto the baseline without the later policyAndNewModes feature test, which calls the new run API. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   CliRegressionTest.bootstrapCountsParsedRulesEvenWhenRuleKeywordHasNewline:51 CLI output was: ShipSafe bootstrap ready: 0 policy rules available.
 ==> expected: <true> but was: <false>
[ERROR]   CliRegressionTest.invalidGithubArgumentsExitWithoutStackTrace:58->assertBadCommand:71 Exception in thread "main" java.lang.IllegalArgumentException: repository must be in owner/name form
	at edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient.validateRepoAndId(HttpGitHubActionsClient.java:239)
	at edu.nust.seecs.shipsafe.github.HttpGitHubActionsClient.listRunJobs(HttpGitHubActionsClient.java:62)
	at edu.nust.seecs.shipsafe.github.GitHubActionsFailureSource.load(GitHubActionsFailureSource.java:48)
	at edu.nust.seecs.shipsafe.ShipSafe.runReadOnlyGitHubCheck(ShipSafe.java:174)
	at edu.nust.seecs.shipsafe.ShipSafe.main(ShipSafe.java:69)
 ==> expected: <false> but was: <true>
```

Additional independent baseline assertions are preserved in [baseline-cli-maven.txt](runs/baseline-cli-maven.txt).

ShipSafe counted source lines rather than parsed rules and performed GitHub argument checks too late. Its usage path returned normally from main.

## Fix and verification

Route commands through run(args, out, err), validate argument counts and repository/run syntax before constructing the client, print concise diagnostics and return nonzero status for invalid input. Bootstrap uses RuleSet.size(). Stream decisions print live with worker names, then a run-ordered summary and counts. Invalid stream counts print usage.

Regression tests: [CliRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/CliRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=CliRegressionTest' test
```

The focused regression tests pass with assertions enabled.
