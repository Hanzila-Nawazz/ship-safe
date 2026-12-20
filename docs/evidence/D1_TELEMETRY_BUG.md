# D1 bug report: Secrets and excerpt bounds

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

Quoted API credentials, Basic authorization, AWS access keys, and multiline private keys reached evidence. Embedded newlines could also evade the retained-line limit. Stored escalations retained exception credentials in their action text.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   TelemetryRegressionTest.countsEmbeddedNewlinesAgainstExcerptLimit:36 expected: <true> but was: <false>
[ERROR]   TelemetryRegressionTest.masksApiToken:50->assertMasked:69 Multiple Failures (2 failures)
	org.opentest4j.AssertionFailedError: abc123secret ==> expected: <false> but was: <true>
	org.opentest4j.AssertionFailedError: abc123secret ==> expected: <false> but was: <true>
[ERROR]   TelemetryRegressionTest.masksAwsAccessKey:60->assertMasked:69 Multiple Failures (2 failures)
	org.opentest4j.AssertionFailedError: AKIAABCDEFGHIJKLMNOP ==> expected: <false> but was: <true>
	org.opentest4j.AssertionFailedError: AKIAABCDEFGHIJKLMNOP ==> expected: <false> but was: <true>
[ERROR]   TelemetryRegressionTest.masksBasicAuthorization:55->assertMasked:69 Multiple Failures (2 failures)
	org.opentest4j.AssertionFailedError: dXNlcjpwYXNzd29yZA== ==> expected: <false> but was: <true>
	org.opentest4j.AssertionFailedError: dXNlcjpwYXNzd29yZA== ==> expected: <false> but was: <true>
[ERROR]   TelemetryRegressionTest.masksJsonCredentials:20 expected: <false> but was: <true>
[ERROR]   TelemetryRegressionTest.masksMultilineQuotedCredential:29 Splitting the log into lines must not expose the remainder of the credential ==> expected: <false> but was: <true>
[ERROR]   TelemetryRegressionTest.masksPemBody:65->assertMasked:69 Multiple Failures (2 failures)
	org.opentest4j.AssertionFailedError: private-body ==> expected: <false> but was: <true>
	org.opentest4j.AssertionFailedError: private-body ==> expected: <false> but was: <true>
[ERROR]   AdviceWorkerRegressionTest.workerErrorDoesNotExposeCredentialInStoredAction:47 expected: <false> but was: <true>
[ERROR]   ExecutionRegressionTest.retryApiFailureDoesNotExposeCredentialInStoredAction:105 expected: <false> but was: <true>
```

EvidenceSanitizer matched only unquoted keys and bearer tokens; LogExcerpt split text before redaction and counted list elements rather than physical lines. ActionOutcome sanitized its summary but did not sanitize escalation messages.

## Fix and verification

Mask quoted key-value credentials, Basic headers, AWS keys and entire PEM blocks. Sanitize joined log text before splitting and bounding it. Sanitize escalation action text at the shared audit record boundary.

Regression tests: [TelemetryRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/telemetry/TelemetryRegressionTest.java), [WorkerRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/concurrency/WorkerRegressionTest.java), [ExecutionRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/execution/ExecutionRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=TelemetryRegressionTest,WorkerRegressionTest,ExecutionRegressionTest' test
```

The focused regression tests pass with assertions enabled.
