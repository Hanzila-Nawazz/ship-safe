# ShipSafe

ShipSafe is a Java incident agent for failed GitHub Actions builds and deployments, built for SE314 Software Construction. It reads logs, extracts evidence, and evaluates rules written in the ShipSafe policy language.

- **Live GitHub check.** Read a specific failed job, show the matching policy rule, and print the decision with the runner's diagnostic. The `--github` command is read-only.
- **Offline operations demo.** Process several incidents through concurrent workers, suppress a duplicate, and demonstrate a bounded retry, an allowlisted repair proposal, and escalation with simulated GitHub writes.
- **Policy and diagnosis.** Parse custom policy files, trace upstream workflow failures, and evaluate a seeded stream of simulated telemetry across workers.

Assignment 2 was submitted with ten rules and fifteen expected decisions. The core project and both bug reports were merged through [PR #17](https://github.com/Hanzila-Nawazz/ship-safe/pull/17). Use the [project checklist](docs/PROJECT_CHECKLIST.md) for milestone status and the [demo runbook](docs/handoff/DEMO.md) for the rehearsal commands.

## Get started

Install **JDK 17 or newer** and Git. The Maven Wrapper is included, so a separate Maven installation is not needed. The first build needs internet access to download Maven and dependencies.

From the repository root on Linux/macOS:

```bash
sh ./mvnw -B -DargLine=-ea clean verify
java -ea -jar target/ship-safe.jar
java -ea -jar target/ship-safe.jar --demo
java -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl
java -ea -jar target/ship-safe.jar --stream 12
java -ea -jar target/ship-safe.jar --diagnose
```

On Windows PowerShell:

```powershell
.\mvnw.cmd -B -DargLine=-ea clean verify
java -ea -jar target/ship-safe.jar
java -ea -jar target/ship-safe.jar --demo
java -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl
java -ea -jar target/ship-safe.jar --stream 12
java -ea -jar target/ship-safe.jar --diagnose
```

The default build creates the runnable JAR. See the [build guide](docs/BUILD.md) for details. Invalid usage and malformed policies exit nonzero with a diagnostic. The [demo runbook](docs/handoff/DEMO.md) includes the read-only GitHub command and sample inputs.

To run the original Assignment 2 examples:

```powershell
cd src/policy
java PolicyExamplesVerifier.java
```

On Linux, run the same two commands in a shell. That checker should end with `PASS: 10 valid rules; 15 matching examples.` Return to the repository root before using the Maven commands again.

## Where to work

| Area | Purpose |
| --- | --- |
| `src/policy/` | Deployment DSL rules, policy examples, and a standalone baseline checker. |
| `src/main/java/edu/nust/seecs/shipsafe/` | Java application code and its core, policy, diagnosis, and advice subpackages. |
| `src/test/java/edu/nust/seecs/shipsafe/` | Automated Java tests. |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/` | Repeatable build and dependency configuration. |
| `docs/` | Course handouts, build instructions, design context, team plan, and milestone evidence. |
| `docs/handoff/` | Review history, demo runbook, and CEP evidence map. |

Build output goes into `target/` and is ignored by Git. Keep credentials in local environment variables or ignored `.env` files; never commit them.

## Team workflow

Hanzila owns the policy side (rule collection, ANTLR grammar, AST, evaluator, recursive diagnosis, and model-assisted suggestions). Aryan owns telemetry and operations (immutable events, run state, concurrent workers, GitHub Actions adapter, retries, and safe repair PRs). Both lanes are merged. Final rehearsal and submission are shared. See the [two-person plan](docs/TEAM_WORK_PLAN.md).

Work on focused `feature/*` or `bugfix/*` branches. Run the build, document the behavior and tests, then open a pull request for the other teammate to review. Update the [checklist](docs/PROJECT_CHECKLIST.md) and relevant context notes as each milestone is approved. Request peer review before merging to `main`. PRs #2 and #17 were merged without recorded reviews.

## More detail

- [Build setup and troubleshooting](docs/BUILD.md)
- [Current file map and status](docs/README.md)
- [Assignment 2 language and handoff context](docs/assignment2/ASSIGNMENT_2_CONTEXT.md)
- [Full project checklist](docs/PROJECT_CHECKLIST.md)
- [Team work plan](docs/TEAM_WORK_PLAN.md)
- [B2 architecture and shared contracts](docs/architecture/B2_ARCHITECTURE.md)
- [B4 rule collection design and evidence](docs/architecture/B4_RULE_COLLECTION.md)
- [B5 ANTLR parser and rule AST](docs/architecture/B5_ANTLR_PARSER.md)
