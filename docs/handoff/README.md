# ShipSafe handoff for Aryan

The core PRs through #16 have merged. The steps and test counts below record the original handoff and remain available as review history. For the current workflow, use the [demo runbook](DEMO.md), [project checklist](../PROJECT_CHECKLIST.md), and [CEP evidence map](CEP_EVIDENCE.md).

## 1. Confirm the starting point

Assignment 2 was submitted. B1 and B2 are merged. Hanzila has pushed the B4 rule collection, B5 parser, B6 evaluator, B7 diagnosis, C3 advice, and his D1 bug fix. The recorded remote branch tips below are the handoff baseline. Check GitHub for later pushes, review comments, and PR status.

You need repository access, Git, and JDK 17 or newer. If you need a fresh checkout, run `git clone https://github.com/Hanzila-Nawazz/ship-safe.git` and enter `ship-safe`. The [build guide](../BUILD.md) covers first-time Maven Wrapper downloads and troubleshooting. From the repository root, run:

```powershell
java -version
git status --short
git fetch origin
git branch -r
```

## 2. Review the policy PRs

Open the [ShipSafe pull request list](https://github.com/Hanzila-Nawazz/ship-safe/pulls) and match each PR by its head branch. The base is the branch the PR compares against. B4 is the first review. B5, B6, B7, and D1 were reported as drafts. C3 was pushed after its Ollama run and is ready for a PR if one is still missing.

| Order | Head branch and verified baseline | Initial base | What to verify | Regular tests passed at baseline |
| --- | --- | --- | --- | --- |
| B4 | `feature/policy-rule-adt` · `a9a96b3` | `main` | Source order, unique rule names, AF and RI, and defensive copies. [B4 evidence](../architecture/B4_RULE_COLLECTION.md) | 9 |
| B5 | `feature/policy-antlr-parser` · `81611d6` | B4 head | Ten rules parse, the AST is typed, and bad policy text produces line and column diagnostics. [B5 evidence](../architecture/B5_ANTLR_PARSER.md) | 15 |
| B6 | `feature/policy-rule-engine` · `1a15966` | B5 head | All 15 examples, priority, file-order ties, retry limits, and default escalation. [B6 evidence](../architecture/B6_TEST_PLAN.md) | 21 |
| B7 | `feature/policy-root-cause` · `1dd1445` | B6 head | Dependency paths, multiple candidates, missing data, cycles, and termination. [B7 evidence](../architecture/B7_ROOT_CAUSE_PLAN.md) | 30 |
| C3 | `feature/policy-ai-advice` · `3600a36` | B7 head | Advice quotes evidence and preserves escalation. The local Ollama smoke test is recorded separately. [C3 evidence](../architecture/C3_INCIDENT_ADVICE.md#local-model-evidence) | 39 |
| D1 | `bugfix/policy-diagnosis-depth` · `9c4dbc5` | C3 head | The regression fails on `3600a36` and passes with the fix. [D1 report](../evidence/D1_DIAGNOSIS_DEPTH_BUG.md) | 40 |

For each PR:

1. Confirm **Files changed** shows the intended milestone. Review the contracts, implementation, and tests together. Use the last column as a baseline reference because fixes can add tests.
2. Fetch the branch and check out the exact remote head locally. This example uses B4. Substitute the next head from the table for later reviews.

   ```powershell
   git fetch origin
   git switch --detach origin/feature/policy-rule-adt
   git rev-parse --short HEAD
   $env:SHIPSAFE_RUN_LIVE_ADVICE = 'false'
   $env:SHIPSAFE_RUN_OLLAMA_ADVICE = 'false'
   .\mvnw.cmd -DargLine=-ea clean test
   ```

3. Leave a GitHub review with the tested SHA, command, result, and any issue you found. Request changes for a defect. Hanzila pushes fixes to his branch and reruns tests. Approve when the current changes and checks satisfy the milestone. Coordinate with Hanzila to mark a draft ready when it is next in line.
4. Merge **B4 → B5 → B6 → B7 → C3 → D1** after approval and passing checks. Once a parent PR merges, verify the next PR's base and compare it against updated `main`. Hanzila updates the child branch if required. Inspect the new diff and rerun the build before merging. If a squash or rebase merge makes parent changes reappear, have the branch owner replay only the child commits onto `main` and review the resulting diff. Keep the parent branch available until its child has been moved. [GitHub guide to changing a PR base](https://docs.github.com/en/pull-requests/how-tos/create-pull-requests/changing-the-base-branch-of-a-pull-request)

Reviewing the policy PRs does not depend on finishing telemetry or run state. Start independent operations work from updated `main` on focused feature branches. When it needs a pending policy component, use an explicit integration branch or a test double for the agreed contract until the component merges. Hanzila reviews Aryan's PRs.

## 3. Build telemetry and shared run state

1. **B3 telemetry.** Start with [the B2 contracts](../architecture/B2_ARCHITECTURE.md). Validate workflow and job identities, normalize the four policy inputs, and bound and sanitize the evidence before saving or displaying it. Preserve immutable event and decision values. Test invalid inputs, secret masking, size limits, and defensive copies of any mutable inputs or outputs.
2. **B4 run state.** Store per-run decisions, action claims, and outcomes behind a small API. Define which identifiers distinguish a repository, run, and attempt. Document the abstraction function and invariant, add the required `assert checkRep()` checks, and test for representation exposure. Record the state a retry or repair can move through and make the claim operation indivisible so concurrent workers cannot both claim the same action.
3. **B8 workers.** Feed normalized events through a thread-safe queue and multiple workers. Test unrelated runs in parallel and repeated events for the same run. Show that repeated or concurrent inputs produce one action claim and that each run retains the right outcome. Document which mechanism protects each shared resource.

The read-only C1 checkpoint can proceed with the agreed event contract while B8 is in development. C2 execution uses the run-state and action-claim checks.

## 4. Deliver the first live GitHub decision

C1 starts with the [real demo run](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873) in `Hanzila-Nawazz/ship-safe-failure-demo`. The [captured job excerpts](../../src/test/resources/github-actions/demo-failures/README.md) give a repeatable offline record. Use a controlled demo repository and a credential limited to read access for this step. GitHub documents the job listing and log download permissions. [Workflow jobs API](https://docs.github.com/en/rest/actions/workflow-jobs)

1. Accept the repository and run ID as explicit inputs. Start with run `48984716873` and find the `compile-failure` job using `GET /repos/{owner}/{repo}/actions/runs/{run_id}/jobs`. Use its ID with `GET /repos/{owner}/{repo}/actions/jobs/{job_id}/logs`. If the saved run's logs are unavailable, rerun the demo workflow and record the new run ID.
2. Find the compiler error in the failed step output, sanitize the excerpt, and produce a `FailureEvent` with `kind=compilation_error` and `stage=build`. A generic exit code confirms failure without identifying its cause. Use the captured test failure and missing-setting logs for more classification tests. For the missing-setting case, check that an echoed shell command by itself is insufficient evidence.
3. Load the packaged policy with `DslParser` and evaluate the event with `DslRuleEngine`. Show the run and job, safe evidence, matched rule `COMPILATION_ERROR`, and the `suggest` action in the terminal. Keep this first checkpoint read-only. Test missing access, missing logs, and unrecognized errors with a clear diagnostic or conservative escalation.
4. For live B7, add a dependent job to the demo workflow so its skip can be traced to a failed prerequisite. Supply the graph with job outcomes and dependency links from the matching workflow definition. Show the candidate path and report ambiguity or missing data. If an escalated incident warrants advice, pass sanitized evidence and the existing decision to C3. Use a local Ollama model for the free demo.

## 5. Add controlled actions and verify the outcome

1. **C2 retry.** Use the B6 decision, retry cap, and the B4 action claim before executing a retry in the demo repository. Record the request and observe the following attempt. Verify the result and test exhausted retries, transport failures, and duplicate events.
2. **C2 repair proposal.** Keep the first fixer deterministic and allowlisted. For the Java formatting case, use a repair branch, validate the result, and open a PR for a teammate to review. The deployment branch changes through its normal review flow. Record failed validation and escalation as well as successful follow-up.
3. **Second D1 bug.** Pick a reproducible defect from the operations baseline. Save the commit, input, failing assertion or diagnostic, explanation, fix, and passing regression. Use [Hanzila's report](../evidence/D1_DIAGNOSIS_DEPTH_BUG.md) as a format reference. Link the reviewed bugfix PR in the evidence map.

## 6. Close out the CEP together

1. **D2 integration.** Test the final CLI from a clean checkout against the saved fixtures and a real demo run. Cover malformed policy, unknown failure, incomplete diagnosis, failed repair validation, exhausted retry, and concurrent duplicates. Show the event, rule, evidence, action or escalation, and follow-up status when applicable.
2. **D3 grading evidence.** Fill the remaining rows in the [CEP evidence map](CEP_EVIDENCE.md). Record final SHAs, merged PR links with peer reviews, test results, both bug reports, the concurrency explanation, and the live run link. Audit public Javadocs, AF and RI documentation, assertions, and diagrams against the submitted code.
3. **D3 presentation and viva.** Rehearse the [demo](DEMO.md). Hanzila explains parsing, rule evaluation, recursive diagnosis, and the advice boundary. Aryan explains live telemetry, shared run state, concurrency, action claims, and verification. Both should be able to show the full failure-to-follow-up flow and describe its limits.
4. **Final handoff.** Update the root README with the actual run command and prerequisites. Mark a milestone complete in the [project checklist](../PROJECT_CHECKLIST.md) when its review gate and evidence are satisfied.
