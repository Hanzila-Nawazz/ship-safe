# ShipSafe

ShipSafe is a Java incident agent for failed GitHub Actions builds and deployments, built for SE314 Software Construction. It reads logs, extracts evidence, and evaluates rules written in the ShipSafe policy language.

- **Live GitHub check.** Read a specific failed job, show the matching policy rule, and print the decision with the runner's diagnostic. The `--github` command is read-only.
- **Offline operations demo.** Process several incidents through concurrent workers, suppress a duplicate, and demonstrate a bounded retry, an allowlisted repair proposal, and escalation with simulated GitHub writes.
- **Diagnosis and local advice.** Trace upstream workflow failures and demonstrate evidence-linked suggestions with Ollama through focused tests.

Assignment 2 was submitted with ten rules and fifteen expected decisions. The core project and both bug reports were merged through [PR #16](https://github.com/Hanzila-Nawazz/ship-safe/pull/16). Use the [project checklist](docs/PROJECT_CHECKLIST.md) for milestone status and the [demo runbook](docs/handoff/DEMO.md) for the rehearsal commands.

## Get started

Install **JDK 17 or newer** and Git. The Maven Wrapper is included, so a separate Maven installation is not needed. The first build needs internet access to download Maven and dependencies if they are not already cached.

From the repository root:

```powershell
.\mvnw.cmd -B -DargLine=-ea clean verify
java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe
```

On macOS or Linux, use `sh ./mvnw -B -DargLine=-ea clean verify`. The final-polish build passed 73 tests with two optional model checks skipped. The no-argument command reports ten policy rules. Follow the [demo runbook](docs/handoff/DEMO.md) to run the offline and live CLI modes.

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
| `docs/handoff/` | Review history, demo runbook, and CEP evidence map. |

Build output goes into `target/` and is ignored by Git. Keep credentials in local environment variables or ignored `.env` files; never commit them.

## Team workflow

Hanzila owns the policy side (rule collection, ANTLR grammar, AST, evaluator, recursive diagnosis, and AI-assisted suggestions). Aryan owns telemetry and operations (immutable events, run state, concurrent workers, GitHub Actions adapter, retries, and safe repair PRs). Both lanes are merged. Final rehearsal and submission are shared. See the [two-person plan](docs/TEAM_WORK_PLAN.md).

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
