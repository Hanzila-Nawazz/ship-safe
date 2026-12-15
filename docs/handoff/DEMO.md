# ShipSafe demo runbook

The policy and diagnosis demo can run from the D1 branch and includes the pushed B4–B7 and C3 code. The live GitHub integration and follow-up section supplies acceptance scenarios for D2. It becomes runnable after the operations components and final CLI are integrated.

## 1. Run the clean policy and diagnosis suite

Use JDK 17 or newer and run from the repository root on `bugfix/policy-diagnosis-depth` at `9c4dbc5` or a later branch that contains it. Cache the Maven dependencies first if you want to disconnect from the internet during the demo.

```powershell
git rev-parse --short HEAD
$env:SHIPSAFE_RUN_LIVE_ADVICE = 'false'
$env:SHIPSAFE_RUN_OLLAMA_ADVICE = 'false'
.\mvnw.cmd -DargLine=-ea clean test
```

The handoff baseline passes **40 tests**, with **2 opt-in model checks skipped**. The Surefire summary may report 42 tests total including those skips. With dependencies already cached, add Maven's `-o` flag for an offline run. The routine tests use saved inputs, a stand-in model, and local HTTP servers.

## 2. Show what those tests prove

Run the focused checks below to keep the demo short, or show their results from the clean suite. The tests assert the expected results. The current CLI prints a bootstrap summary, so use the tests and linked source to demonstrate these components until D2 integrates them.

| Show | Focused selector for `-Dtest` | Expected result |
| --- | --- | --- |
| Rule collection | `RuleSetTest` | The collection retains file order, rejects invalid entries, and protects the stored list. |
| Successful parsing and error recovery | `DslParserTest` | All ten rules load. The malformed rule returns a line and column, and the next valid policy parses. |
| A rule decision | `DslRuleEngineTest` | The fifteen [baseline cases](../../src/policy/policy_examples.tsv) pass. A network timeout with one prior retry requests a retry after 30 seconds. At two prior retries it escalates. |
| Upstream diagnosis | `WorkflowGraphTest` | Starting from skipped `deploy` traces through `test` to failed `build`. A short route can reveal a candidate when a long route hits the limit. |
| Advice on escalation | `IncidentAdviserTest` | The advice quotes captured evidence and B6's escalation stays in force, including when the provider is unavailable. |

For example, the parser and evaluator can be demonstrated together:

```powershell
.\mvnw.cmd -DargLine=-ea '-Dtest=DslParserTest,DslRuleEngineTest' test
```

Show the [D1 baseline assertion and passing result](../evidence/D1_DIAGNOSIS_DEPTH_BUG.md) side by side. Follow the reproduction steps in a separate checkout if presenting the failure live.

## 3. Show real local AI advice

With the downloaded `qwen2.5:1.5b` model and local-only Ollama running, follow the [C3 setup](../architecture/C3_INCIDENT_ADVICE.md#run-the-demo-with-a-local-model). The test sends a synthetic Java version mismatch and displays `DEFAULT / escalate`, a possible cause, a next check, a quote, and uncertainty. Read the advice against the excerpt. The exact wording may vary. The [recorded C3 output](../architecture/C3_INCIDENT_ADVICE.md#local-model-evidence) is a reference.

## 4. Rehearse the integrated demo after C1, B8, and C2

| Scenario | What the audience should see | Evidence to capture |
| --- | --- | --- |
| C1 read-only run | ShipSafe fetches the compiler log from GitHub, identifies `compilation_error`, and shows `COMPILATION_ERROR` with a suggestion. | Run and job links, sanitized evidence, and terminal decision. |
| B7 live diagnosis | A skipped dependent job has a failed upstream prerequisite, and ShipSafe explains that path. | Workflow definition, job outcomes, and candidate path. |
| B8 concurrent events | Multiple events are handled and duplicate delivery yields one allowed action for the same run and action key. | Repeatable tests and the synchronization explanation. |
| C2 controlled retry and repair | An eligible retry is bounded, a repair proposal is validated on its branch, and ShipSafe records the follow-up result. | Attempt counts, audit entries, repair PR, validation output, and following run. |
| Escalation and C3 | An unknown or complex failure reaches a developer with sanitized evidence. Advice can help explain it while the policy decision remains authoritative. | The escalation reason, any advice, and the final recorded outcome. |

Use the [saved GitHub demo logs](../../src/test/resources/github-actions/demo-failures/README.md) as a reproducible fallback and label that path as fixture-based. For the live demonstration, record the actual run IDs and test the final supported command from a clean checkout before rehearsing.
