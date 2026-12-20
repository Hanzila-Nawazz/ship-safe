# ShipSafe demo runbook

Use the same reviewed commit for the build, rehearsal, and submission evidence. The live GitHub command reads failed jobs and prints policy decisions. The offline demo uses stand-ins for GitHub writes so retries and repairs are repeatable.

## 1. Build and run the tests

Use JDK 17 or newer from the repository root. The first build downloads Maven and dependencies.

Windows PowerShell:

```powershell
.\mvnw.cmd -B -DargLine=-ea clean verify
```

Linux/macOS:

```bash
sh ./mvnw -B -DargLine=-ea clean verify
```

The suite contains **119 tests**, including two optional model smoke tests. The default build creates `target/ship-safe.jar`.

## 2. Run the repeatable CLI demo

```powershell
java -ea -jar target/ship-safe.jar
java -ea -jar target/ship-safe.jar --demo
java -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl
java -ea -jar target/ship-safe.jar --stream 12
java -ea -jar target/ship-safe.jar --diagnose
' rule broken ' | Set-Content -Encoding ascii target/invalid.dsl
java -ea -jar target/ship-safe.jar --policy target/invalid.dsl
$LASTEXITCODE
```

Linux:

```bash
java -ea -jar target/ship-safe.jar
java -ea -jar target/ship-safe.jar --demo
java -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl
java -ea -jar target/ship-safe.jar --stream 12
java -ea -jar target/ship-safe.jar --diagnose
printf 'rule broken\n' > target/invalid.dsl
java -ea -jar target/ship-safe.jar --policy target/invalid.dsl
echo $?
```

The invalid policy prints line:column diagnostics and exits nonzero. The stream prints live worker decisions followed by a reproducible run-ordered summary and final counts; the diagnosis shows the compile failure reached through package and deploy. Actual outputs are in [CLI runs](../evidence/runs/cli.txt).

The first command reports ten policy rules. The demo processes four incidents and skips one duplicate. Expect two escalations, a retry that resolves on attempt two, and an allowlisted repair proposal. The displayed repair URL belongs to the offline simulation. [Operations design](../architecture/B8_OPERATIONS_DESIGN.md)

## 3. Read real GitHub Actions failures

Use a GitHub token with read access to the demo repository and its Actions runs. Run these commands in the same PowerShell session as step 1. The prompt hides the token.

```powershell
$secret = Read-Host 'GitHub token' -AsSecureString
$env:GITHUB_TOKEN = [pscredential]::new('github', $secret).GetNetworkCredential().Password
Remove-Variable secret
try {
    foreach ($job in @('150665448492', '150665448812', '150665448949')) {
        java -ea -jar target/ship-safe.jar --github Hanzila-Nawazz/ship-safe-failure-demo 48984716873 $job
    }
} finally {
    Remove-Item Env:GITHUB_TOKEN
}
```

Linux equivalent for the live read-only check (requires network access):

```bash
read -rs -p 'GitHub token: ' GITHUB_TOKEN
export GITHUB_TOKEN
for job in 150665448492 150665448812 150665448949; do
    java -ea -jar target/ship-safe.jar --github Hanzila-Nawazz/ship-safe-failure-demo 48984716873 "$job"
done
unset GITHUB_TOKEN
```

| Job | Matched rule and decision | Expected evidence |
| --- | --- | --- |
| [compile-failure](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448492) | `COMPILATION_ERROR` suggests a developer check | `Broken.java:2: error: incompatible types` |
| [missing-deploy-setting](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448812) | `MISSING_SECRET` escalates | The runner reports a missing deployment secret by name. |
| [test-failure](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448949) | `ORDINARY_TEST_FAILURE` suggests reproducing the test | `java.lang.AssertionError: Expected 5 but was 4` |

Use the [saved GitHub excerpts](../../src/test/resources/github-actions/demo-failures/README.md) as a fallback if GitHub or the run logs are unavailable. `--github` only reads the job and evaluates its policy. A live retry or repair PR and subsequent workflow would need a separate controlled exercise.

## 4. Show the course requirements

Run the focused tests from the repository root using `.\mvnw.cmd -DargLine=-ea -Dtest=ClassName test` on PowerShell or `sh ./mvnw -B -DargLine=-ea -Dtest=ClassName test` on Linux.

| Show | Test class | Expected result |
| --- | --- | --- |
| Rule collection | `RuleSetTest` | The collection retains file order, rejects invalid entries, and protects its stored list. |
| ANTLR parsing and error recovery | `DslParserTest` | Ten rules load. A malformed rule returns a line and column, and a corrected policy parses. |
| DSL evaluation | `DslRuleEngineTest` | All fifteen [baseline cases](../../src/policy/policy_examples.tsv) pass. The policy requests a 30-second retry for a network timeout within its limit. |
| Upstream diagnosis | `WorkflowGraphTest` | A skipped deployment traces through its prerequisites to a failed build. Cycles and the depth limit terminate the search. |
| Concurrent actions and repair follow-up | `ConcurrentIncidentProcessingTest`, `RepairFollowUpTest` | Workers suppress duplicate actions. The local HTTP test confirms the executor follows the workflow for the manually merged repair. |

Show the failing assertions and passing regressions in the [diagnosis depth report](../evidence/D1_DIAGNOSIS_DEPTH_BUG.md) and [duplicate action report](../evidence/D1_DOUBLE_CLAIM_BUG.md). Use a separate checkout to reproduce each baseline.

## 5. Show local AI advice

Use the installed `qwen2.5:1.5b` model and the [C3 Ollama setup](../architecture/C3_INCIDENT_ADVICE.md#run-the-demo-with-a-local-model). The focused smoke test sends a synthetic Java version mismatch. Show `DEFAULT / escalate`, the suggested cause and next check, the evidence quote, and the uncertainty. The policy decision still controls the action.

For submission, record the rehearsed commit, test count, demo run and job links, and which sections each teammate will present. [CEP evidence map](CEP_EVIDENCE.md)
