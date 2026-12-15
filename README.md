# ShipSafe

ShipSafe is our SE314 Software Construction semester project. We are building a Java agent that responds to failed GitHub Actions builds and deployments. It will read failure information, apply rules written in our small deployment language, and choose a controlled response: retry a temporary failure, propose a reviewed repair for a known safe fix, or explain why a developer needs to step in.

The final product is a **runnable Java tool with a clear command-line view**. A live or simulated failure will show the matched rule, the decision, and what happened afterward. The current command-line program is only a build bootstrap; monitoring and repair behavior come in later milestones.

## Project status

- **Assignment 2: submitted.** It produced ten DSL rules, fifteen sample events, and a small Java checker. These remain the policy baseline for the final project.
- **B1 build foundation: complete and merged.** Aryan verified the bootstrap from a fresh Windows/JDK 17 clone, confirmed the CLI and Assignment 2 checker, and approved PR #1. Hanzila merged it into `main`.
- **B2 architecture and contracts: complete and merged.** PR #2 merged into `main` at `d03052d`. The shared failure, decision, action, source, and rule-engine contracts are recorded in the [design note](docs/architecture/B2_ARCHITECTURE.md).
- **Parallel work:** Aryan is starting B3 telemetry. Hanzila's B4 rule collection is implemented on `feature/policy-rule-adt` and awaits review; Aryan owns B4's separate run-state repository. See the [B4 design note](docs/architecture/B4_RULE_COLLECTION.md).
- **B5 ANTLR parser: implemented for review** on `feature/policy-antlr-parser`, based on the B4 branch while its PR is open. It reads the ten unchanged DSL rules into typed values and returns controlled diagnostics for bad rules. See the [B5 design note](docs/architecture/B5_ANTLR_PARSER.md).
- **B6 rule evaluation: implemented for review** on `feature/policy-rule-engine`, based on B5. The evaluator applies the parsed policy to a failure and returns a decision. All 15 baseline cases pass through the parser and evaluator. See the [B6 test plan](docs/architecture/B6_TEST_PLAN.md).
- **Later work:** root-cause tracing, concurrency, live GitHub Actions integration, controlled actions, and the final demo. The [project checklist](docs/PROJECT_CHECKLIST.md) tracks each part.

## Get started

Install **JDK 17 or newer** and Git. The Maven Wrapper is included, so a separate Maven installation is not needed. The first build needs internet access to download Maven and dependencies if they are not already cached.

From the repository root:

```powershell
.\mvnw.cmd clean test
java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe
```

On macOS or Linux, use `sh ./mvnw clean test` for the build. The B6 branch has 21 passing tests with assertions enabled. The CLI currently prints `ShipSafe bootstrap ready: 10 policy rules available.`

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
| `src/main/java/edu/nust/seecs/shipsafe/` | Java application code. The nested folders represent the single package `edu.nust.seecs.shipsafe`. |
| `src/test/java/edu/nust/seecs/shipsafe/` | Automated Java tests. |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/` | Repeatable build and dependency configuration. |
| `docs/` | Course handouts, build instructions, design context, team plan, and milestone evidence. |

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
