# B6 rule evaluation test plan

B6 takes a `FailureEvent` and returns a `Decision`. The tests load the policy through B5's `DslParser`, give the evaluator a structured event, and check the matched rule, action, and explanation. The existing `src/policy/policy_examples.tsv` supplies all 15 baseline cases. The GitHub log collection exercise below prepares separate evidence for C1.

| Case | Expected result |
| --- | --- |
| Run all 15 TSV rows against the bundled policy | Each row returns its expected rule name and action type. |
| Network timeout with 1 previous attempt, then 2 | `NETWORK_TIMEOUT` with a 30-second retry, then `DEFAULT` escalation. |
| Deployment health failure in `deploy`, then in `build` | `DEPLOY_HEALTH_CHECK_FAILED` in `deploy`, then `DEFAULT` escalation. |
| Two matching rules with the higher priority rule listed second | The second rule wins. Use distinct actions to check the returned decision. |
| Two matching rules with equal priority, then reverse their order | The first rule wins in both runs. |
| Small policies with `attempts == 0` and `knownFlaky == true` | The comparisons match the intended values and reject the opposite values. |
| Unknown failure or a policy with no matching rule | Return `DEFAULT` and an escalation with a useful reason. |

The overlap tests use small policy strings parsed by B5. Fixture events carry sanitized evidence. The suite verifies the retry delay and rejects an unbounded retry created directly in Java.

## Implementation and verification

`DslRuleEngine` walks the parsed rules in file order. A match replaces the current winner only at a higher priority. A rule with joined conditions matches when both conditions hold. A decision includes the rule name, the requested action, and a reason based on the structured event and its sanitized evidence. When no rule matches, the decision requests escalation under `DEFAULT`.

`DslRuleEngineTest` covers all 15 baseline rows and the focused cases above. The clean Maven test run with assertions enabled passed 21 tests, including six B6 tests. Hanzila reviewed B6, pushed `feature/policy-rule-engine`, and opened a draft PR. Peer review and merge follow B4 and B5. See [B7 workflow failure tracing](B7_ROOT_CAUSE_PLAN.md) for the next milestone's implementation and test evidence.

```powershell
.\mvnw.cmd -DargLine=-ea clean test
```

## Collect real runner logs for C1

The first demo run is complete. Its three excerpts and expected classifications are recorded in [the GitHub Actions test fixtures](../../src/test/resources/github-actions/demo-failures/README.md).

1. Create a separate GitHub repository such as `shipsafe-failure-demo` and initialize it with a README. Use **Add file → Create new file** to create `.github/workflows/failure-samples.yml` on its default branch.
2. Paste the workflow below and commit it in that demo repository. The three jobs are independent, so each can produce its own failure log in one run.
3. Open **Actions → ShipSafe failure samples → Run workflow**, select the default branch, and click **Run workflow**. Open the failed run once it finishes.
4. Open each failed job and expand the step that failed. Copy the relevant lines or use the log menu to download the archive. Keep a short sanitized excerpt for each job, with the run URL, job and step names, expected failure category, and a note that the failure was deliberately triggered. Remove any tokens, credentials, or private details before sharing excerpts.
5. Bring the three excerpts back to ShipSafe. Use the compiler and assertion messages as examples of real tool output. Treat the missing-setting message as a convention used by this demo workflow. Review how another deployment tool reports a missing setting before claiming support for it. A generic exit code is only evidence that the step failed.

See GitHub's guides to [running workflows manually](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/manually-run-a-workflow) and [viewing and downloading logs](https://docs.github.com/en/actions/how-tos/monitor-workflows/use-workflow-run-logs).

```yaml
name: ShipSafe failure samples

on:
  workflow_dispatch:

permissions: {}

jobs:
  compile-failure:
    runs-on: ubuntu-24.04
    steps:
      - name: Compile Java
        run: |
          cat > Broken.java <<'JAVA'
          class Broken {
              int value = "not a number";
          }
          JAVA
          javac Broken.java

  test-failure:
    runs-on: ubuntu-24.04
    steps:
      - name: Run a Java test
        run: |
          cat > DemoTest.java <<'JAVA'
          class DemoTest {
              public static void main(String[] args) {
                  int result = 2 + 2;
                  if (result != 5) {
                      throw new AssertionError("Expected 5 but was " + result);
                  }
              }
          }
          JAVA
          java DemoTest.java

  missing-deploy-setting:
    runs-on: ubuntu-24.04
    steps:
      - name: Validate deployment settings
        run: |
          if [ -z "${SHIPSAFE_DEMO_DEPLOY_TOKEN:-}" ]; then
            echo 'Required deployment secret SHIPSAFE_DEMO_DEPLOY_TOKEN is missing' >&2
            exit 1
          fi
```
