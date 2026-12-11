# ShipSafe

ShipSafe is our SE314 Software Construction semester project. We are building a Java agent that responds to failed GitHub Actions builds and deployments. It will read failure information, apply rules written in our small deployment language, and choose a controlled response: retry a temporary failure, propose a reviewed repair for a known safe fix, or explain why a developer needs to step in.

The final product is a **runnable Java tool with a clear command-line view**. A live or simulated failure will show the matched rule, the decision, and what happened afterward. The current command-line program is only a build bootstrap; monitoring and repair behavior come in later milestones.

## Project status

- **Assignment 2: submitted.** It produced ten DSL rules, fifteen sample events, and a small Java checker. These remain the policy baseline for the final project.
- **B1 build foundation: implemented and pushed** on `feature/project-bootstrap`. The Maven build compiles for Java 17, packages the ten rules, and passed its first JUnit test. Hanzila has also run the build successfully in his own terminal.
- **B1 review still open:** Aryan needs to run the build from a fresh clone and review the bootstrap changes in a pull request. The milestone is complete only after that review and Hanzila's approval.
- **B2 architecture draft:** The shared failure, decision, action, source, and rule-engine contracts now compile, with fake-flow tests and a [design note](docs/architecture/B2_ARCHITECTURE.md). Hanzila reviewed the draft; Aryan's contract review remains before parallel implementation.
- **Later work:** shared contracts, ANTLR parsing and rule execution, immutable telemetry, concurrency, GitHub Actions integration, controlled actions, tests, and the final demo. The [project checklist](docs/PROJECT_CHECKLIST.md) tracks each part.

## Get started

Install **JDK 17 or newer** and Git. The Maven Wrapper is included, so a separate Maven installation is not needed. The first build needs internet access to download Maven and dependencies if they are not already cached.

From the repository root:

```powershell
.\mvnw.cmd clean test
java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe
```

On macOS or Linux, use `sh ./mvnw clean test` for the build. On this B2 branch, the test command should end with `BUILD SUCCESS` and four passing tests. The CLI currently prints `ShipSafe bootstrap ready: 10 policy rules available.`

To run the original Assignment 2 examples:

```powershell
cd src/assignment2
java rulesVerifier.java
```

That checker should end with `PASS: 10 valid rules; 15 matching examples.` Return to the repository root before using the Maven commands again.

## Where to work

| Area | Purpose |
| --- | --- |
| `src/assignment2/` | Original DSL rules, examples, and temporary checker; keep these as baseline fixtures. |
| `src/main/java/edu/nust/seecs/shipsafe/` | Java application code. The nested folders represent the single package `edu.nust.seecs.shipsafe`. |
| `src/test/java/edu/nust/seecs/shipsafe/` | Automated Java tests. |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/` | Repeatable build and dependency configuration. |
| `docs/` | Course handouts, build instructions, design context, team plan, and milestone evidence. |

Build output goes into `target/` and is ignored by Git. Keep credentials in local environment variables or ignored `.env` files; never commit them.

## Team workflow

Hanzila owns the policy side (ANTLR grammar, AST, evaluator, recursive diagnosis, and AI-assisted suggestions). Aryan owns telemetry and operations (immutable events, concurrent workers, GitHub Actions adapter, retries, and safe repair PRs). **Both first agree on the shared event and decision interfaces in B2** so their code can be developed independently. See the [two-person plan](docs/TEAM_WORK_PLAN.md).

Work on focused `feature/*` or `bugfix/*` branches. Run the build, document the behavior and tests, then open a pull request for the other teammate to review. Update the [checklist](docs/PROJECT_CHECKLIST.md) and relevant context notes as each milestone is approved. Do not merge an unreviewed change to `main`.

## More detail

- [Build setup and troubleshooting](docs/BUILD.md)
- [Current file map and status](docs/README.md)
- [Assignment 2 language and handoff context](docs/assignment2/ASSIGNMENT_2_CONTEXT.md)
- [Full project checklist](docs/PROJECT_CHECKLIST.md)
- [Team work plan](docs/TEAM_WORK_PLAN.md)
- [B2 architecture and shared contracts](docs/architecture/B2_ARCHITECTURE.md)
