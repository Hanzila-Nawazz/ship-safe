# ShipSafe demo runbook

Use the same reviewed commit for the build, rehearsal, and submission evidence. The live GitHub command reads failed jobs and prints policy decisions. The offline demo uses stand-ins for GitHub writes so retries and repairs are repeatable.

## 1. Build and run the tests

Use JDK 17 or newer and run from the repository root. The first run downloads Maven dependencies.

```powershell
git rev-parse --short HEAD
$env:SHIPSAFE_RUN_LIVE_ADVICE = 'false'
$env:SHIPSAFE_RUN_OLLAMA_ADVICE = 'false'
.\mvnw.cmd -B -DargLine=-ea clean verify
.\mvnw.cmd -B dependency:build-classpath '-DincludeScope=runtime' '-Dmdep.outputFile=target/runtime-classpath.txt'
$runtimeDependencies = (Get-Content -Raw target/runtime-classpath.txt).Trim()
$shipSafeClassPath = "target/classes;$runtimeDependencies"
```

The final-polish checks pass **73 tests** with **2 optional model smoke tests skipped**. Maven reports 75 total. The offline suite uses saved inputs, a stand-in model, and local HTTP servers.

## 2. Run the repeatable CLI demo

```powershell
java -ea -cp $shipSafeClassPath edu.nust.seecs.shipsafe.ShipSafe
java -ea -cp $shipSafeClassPath edu.nust.seecs.shipsafe.ShipSafe --demo
```

The first command reports ten policy rules. The demo processes four incidents and skips one duplicate. Expect two escalations, a retry that resolves on attempt two, and an allowlisted repair proposal. The displayed repair URL belongs to the offline simulation. [Operations design](../architecture/B8_OPERATIONS_DESIGN.md)

## 3. Read real GitHub Actions failures

Use a GitHub token with read access to the demo repository and its Actions runs. Run these commands in the same PowerShell session as step 1. The prompt hides the token.

```powershell
$secret = Read-Host 'GitHub token' -AsSecureString
$env:GITHUB_TOKEN = [pscredential]::new('github', $secret).GetNetworkCredential().Password
Remove-Variable secret
try {
    foreach ($job in @('150665448492', '150665448812', '150665448949')) {
        java -ea -cp $shipSafeClassPath edu.nust.seecs.shipsafe.ShipSafe --github Hanzila-Nawazz/ship-safe-failure-demo 48984716873 $job
    }
} finally {
    Remove-Item Env:GITHUB_TOKEN
}
```

| Job | Matched rule and decision | Expected evidence |
| --- | --- | --- |
| [compile-failure](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448492) | `COMPILATION_ERROR` suggests a developer check | `Broken.java:2: error: incompatible types` |
| [missing-deploy-setting](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448812) | `MISSING_SECRET` escalates | The runner reports a missing deployment secret by name. |
| [test-failure](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873/job/150665448949) | `ORDINARY_TEST_FAILURE` suggests reproducing the test | `java.lang.AssertionError: Expected 5 but was 4` |

Use the [saved GitHub excerpts](../../src/test/resources/github-actions/demo-failures/README.md) as a fallback if GitHub or the run logs are unavailable. `--github` only reads the job and evaluates its policy. A live retry or repair PR and subsequent workflow would need a separate controlled exercise.

## 4. Show the course requirements

Run the focused tests from the repository root using `.\mvnw.cmd -DargLine=-ea -Dtest=ClassName test`.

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
