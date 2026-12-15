# ShipSafe

ShipSafe is our SE314 Software Construction semester project. We are building a Java agent that responds to failed GitHub Actions builds and deployments. It will read failure information, apply rules written in our small deployment language, and choose a controlled response: retry a temporary failure, propose a reviewed repair for a known safe fix, or explain why a developer needs to step in.

The final product is a **runnable Java tool with a clear command-line view**. A live or simulated failure will show the matched rule, the decision, and what happened afterward. The current command-line program is only a build bootstrap; monitoring and repair behavior come in later milestones.

## Aryan's handoff

Start with the [step-by-step handoff](docs/handoff/README.md). It lists each PR's head, base, review checks, and test results, then walks through the remaining implementation and final submission.

1. **Review the policy PRs in order.** Start with B4, then B5, B6, B7, C3, and D1. Test each PR at its current head, leave a GitHub review, and merge in order after approval and passing checks. The guide explains how to move each child PR to `main`.
2. **Build telemetry and run state.** Complete B3, the run-state half of B4, and B8 concurrency. Hanzila reviews your PRs. Independent operations work can proceed while the policy drafts are in review.
3. **Get the first live GitHub decision.** In C1, read the failed compile job from the [existing demo run](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873) and display the evidence and `COMPILATION_ERROR` decision in read-only mode. Then connect B7 job tracing and C3 advice to the live path.
4. **Finish controlled actions and evidence.** Implement C2 retries, a validated repair PR, and follow-up verification. Complete the second D1 bug report, run D2 integration, and rehearse D3 together. Use the [demo runbook](docs/handoff/DEMO.md) and [CEP evidence map](docs/handoff/CEP_EVIDENCE.md).

## Project status

- **Assignment 2: submitted.** It produced ten DSL rules, fifteen sample events, and a small Java checker. These remain the policy baseline for the final project.
- **B1 build foundation: complete and merged.** Aryan verified the bootstrap from a fresh Windows/JDK 17 clone, confirmed the CLI and Assignment 2 checker, and approved PR #1. Hanzila merged it into `main`.
- **B2 architecture and contracts: complete and merged.** PR #2 merged into `main` at `d03052d`. The shared failure, decision, action, source, and rule-engine contracts are recorded in the [design note](docs/architecture/B2_ARCHITECTURE.md).
- **Parallel work:** Aryan owns B3 telemetry and B4 run state. Hanzila's B4 rule collection has an open PR from `feature/policy-rule-adt`. See the [B4 design note](docs/architecture/B4_RULE_COLLECTION.md).
- **B5 ANTLR parser:** a draft PR from `feature/policy-antlr-parser` targets B4. The parser reads all ten submitted DSL rules and reports diagnostics for invalid rules. See the [B5 design note](docs/architecture/B5_ANTLR_PARSER.md).
- **B6 rule evaluation:** Hanzila reviewed the evaluator and opened a draft PR from `feature/policy-rule-engine`. It depends on B5. All 15 baseline cases pass through the parser and evaluator. See the [B6 test plan](docs/architecture/B6_TEST_PLAN.md).
- **B7 workflow diagnosis:** draft PR from `feature/policy-root-cause` based on B6. It follows job dependencies, shows candidate failed jobs and their paths, and flags incomplete diagnoses. See the [B7 design and tests](docs/architecture/B7_ROOT_CAUSE_PLAN.md).
- **C3 developer advice:** verified with Ollama and pushed to `feature/policy-ai-advice` for review. The adviser adds evidence-linked guidance to an escalation while preserving the policy decision. See the [C3 evidence](docs/architecture/C3_INCIDENT_ADVICE.md#local-model-evidence).
- **D1 bug-fix evidence:** Hanzila's draft PR from `bugfix/policy-diagnosis-depth` fixes a diagnosis defect that hid a failed job reachable by a shorter route. See the [first bug report](docs/evidence/D1_DIAGNOSIS_DEPTH_BUG.md). Aryan's second report is pending.
- **Handoff and grading:** the policy demo and evidence map are ready for review. The full integration demo remains a shared deliverable.
- **GitHub Actions integration:** three runner log excerpts are saved for C1. Live integration, concurrency, controlled actions, and the final demo are tracked in the [project checklist](docs/PROJECT_CHECKLIST.md).

## Get started

Install **JDK 17 or newer** and Git. The Maven Wrapper is included, so a separate Maven installation is not needed. The first build needs internet access to download Maven and dependencies if they are not already cached.

From the repository root:

```powershell
.\mvnw.cmd clean test
java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe
```

On macOS or Linux, use `sh ./mvnw clean test` for the build. The D1 baseline passed 40 regular tests with assertions enabled and skipped two opt-in model checks. The CLI currently prints `ShipSafe bootstrap ready: 10 policy rules available.`

To run the original Assignment 2 examples:

```powershell
cd src/policy
java PolicyExamplesVerifier.java
```

That checker should end with `PASS: 10 valid rules; 15 matching examples.` Return to the repository root before using the Maven commands again.

## Where to work

| Area | Purpose |
| --- | --- |
| `src/policy/` | Deployment DSL rules, policy examples, and a standalone baseline checker. |
| `src/main/java/edu/nust/seecs/shipsafe/` | Java application code and its core, policy, diagnosis, and advice subpackages. |
| `src/test/java/edu/nust/seecs/shipsafe/` | Automated Java tests. |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/` | Repeatable build and dependency configuration. |
| `docs/` | Course handouts, build instructions, design context, team plan, and milestone evidence. |
| `docs/handoff/` | Aryan's handoff guide, demo runbook, and CEP evidence map. |

Build output goes into `target/` and is ignored by Git. Keep credentials in local environment variables or ignored `.env` files; never commit them.

## Team workflow

Hanzila owns the policy side (rule collection, ANTLR grammar, AST, evaluator, recursive diagnosis, and AI-assisted suggestions). Aryan owns telemetry and operations (immutable events, run state, concurrent workers, GitHub Actions adapter, retries, and safe repair PRs). The B2 shared interfaces are merged, so the two lanes can proceed independently. See the [two-person plan](docs/TEAM_WORK_PLAN.md).

Work on focused `feature/*` or `bugfix/*` branches. Run the build, document the behavior and tests, then open a pull request for the other teammate to review. Update the [checklist](docs/PROJECT_CHECKLIST.md) and relevant context notes as each milestone is approved. Do not merge an unreviewed change to `main`.

## More detail

- [Build setup and troubleshooting](docs/BUILD.md)
- [Current file map and status](docs/README.md)
- [Assignment 2 language and handoff context](docs/assignment2/ASSIGNMENT_2_CONTEXT.md)
- [Full project checklist](docs/PROJECT_CHECKLIST.md)
- [Team work plan](docs/TEAM_WORK_PLAN.md)
- [B2 architecture and shared contracts](docs/architecture/B2_ARCHITECTURE.md)
- [B4 rule collection design and evidence](docs/architecture/B4_RULE_COLLECTION.md)
- [B5 ANTLR parser and rule AST](docs/architecture/B5_ANTLR_PARSER.md)
