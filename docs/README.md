# Project Directory and Status

## Purpose

We are building a secure deployment incident agent for the SE314 semester project. It will observe GitHub Actions failures, turn them into structured events, evaluate rules written in our little language, and either retry, propose a safe repair, suggest a fix, or escalate to a developer. Assignment 2 is the first finished piece: ten rules and a small checker.

## Where everything lives

| Path | Purpose |
| --- | --- |
| `README.md` | Project overview, current status, quick start, folder guide, and team workflow. |
| `docs/course/Semester Project CEP (2).docx` | Instructor's full project requirements and grading checkpoints. Read this before deciding whether the final project is complete. |
| `docs/course/Assignment # 2 (3) (1).pdf` | Assignment 2 handout. Its explicit task is to code at least ten rules in the project's little language. |
| `docs/PROJECT_CHECKLIST.md` | Milestones, acceptance checks, and approval gates for the whole project. This is the primary progress tracker. |
| `docs/BUILD.md` | B1 build commands, folder explanation, verification, and exact environment troubleshooting. |
| `docs/architecture/B2_ARCHITECTURE.md` | B2 data flow, component view, shared Java contracts, test partitions, and review gate. |
| `docs/architecture/B4_RULE_COLLECTION.md` | B4 policy ADT meaning, invariant, assertion checks, tests, and B5/B6 handoff. |
| `docs/architecture/B5_ANTLR_PARSER.md` | B5 grammar, parser/AST boundary, controlled diagnostics, test evidence, and B6 handoff. |
| `docs/architecture/B6_TEST_PLAN.md` | B6 rule evaluation cases, implementation evidence, and the GitHub Actions demo workflow. |
| `docs/architecture/B7_ROOT_CAUSE_PLAN.md` | Job dependency search, expected results, and B7 verification. |
| `docs/architecture/C3_INCIDENT_ADVICE.md` | Developer advice, evidence checks, provider setup, and C1 handoff. |
| `docs/evidence/D1_DIAGNOSIS_DEPTH_BUG.md` | Baseline reproduction, failing assertion, fix, and passing B7 regression. |
| `docs/TEAM_WORK_PLAN.md` | Independent work split for Hanzila and Aryan after shared interfaces are agreed. |
| `docs/handoff/` | [Aryan's step-by-step handoff](handoff/README.md), [demo runbook](handoff/DEMO.md), and [CEP evidence map](handoff/CEP_EVIDENCE.md). |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Java 17/Maven build and checked-in wrapper so teammates use the same command. |
| `.gitignore`, `.gitattributes` | Keep generated/secret files out of Git and preserve wrapper script line endings. |
| `src/main/java/edu/nust/seecs/shipsafe/ShipSafe.java` | Minimal command-line entry point for the B1 build; full agent behavior comes later. |
| `src/test/java/edu/nust/seecs/shipsafe/PolicyResourceTest.java` | First JUnit test; verifies the ten submitted rules are packaged for the application. |
| `src/main/java/edu/nust/seecs/shipsafe/core/` | Merged B2 `FailureEvent`, `Decision`, typed `Action`, `FailureSource`, and `RuleEngine` contracts. |
| `src/test/java/edu/nust/seecs/shipsafe/core/ContractFlowTest.java` | Fake source/engine handoff and basic invalid-value tests for B2. |
| `src/main/java/edu/nust/seecs/shipsafe/policy/` | Hanzila's B4 rule collection, immutable rule value, and condition values. |
| `src/test/java/edu/nust/seecs/shipsafe/policy/RuleSetTest.java` | B4 invalid-input, source-order, and representation-exposure tests. |
| `src/main/antlr4/edu/nust/seecs/shipsafe/policy/antlr/ShipSafeRules.g4` | B5 ANTLR grammar for the submitted rule language. |
| `src/main/java/edu/nust/seecs/shipsafe/policy/DslParser.java` | B5 parser and custom visitors that produce a complete rule set or diagnostics. |
| `src/test/java/edu/nust/seecs/shipsafe/policy/DslParserTest.java` | B5 tests for the ten rules, malformed input, safety limits, and source locations. |
| `src/main/java/edu/nust/seecs/shipsafe/policy/DslRuleEngine.java` | B6 evaluator that chooses a decision from a parsed policy and a structured failure. |
| `src/main/java/edu/nust/seecs/shipsafe/diagnosis/WorkflowGraph.java` | B7 recursive search for candidate failed jobs and dependency paths. |
| `src/test/java/edu/nust/seecs/shipsafe/diagnosis/WorkflowGraphTest.java` | B7 tests for paths, branching, incomplete data, cycles, and immutable results. |
| `src/main/java/edu/nust/seecs/shipsafe/advice/` | C3 adviser, local Ollama provider, and optional hosted provider. |
| `src/test/resources/github-actions/demo-failures/` | Three captured demo job logs with expected classifications for C1. |
| `docs/assignment2/ASSIGNMENT_2_CONTEXT.md` | Design decisions, DSL vocabulary, status, audit history, and handoff notes. |
| `docs/assignment2/ASSIGNMENT_2_README.md` | Plain-language guide to the submitted rule language; retained for the final project. |
| `src/policy/deployment_rules.dsl` | The ten coded rules; the central Assignment 2 requirement and the policy input for the future agent. |
| `src/policy/PolicyExamplesVerifier.java` | Standalone Java checker for the original examples. It is not the final ANTLR parser. |
| `src/policy/policy_examples.tsv` | Fifteen sample events and expected outcomes: ten rule cases and five safety/boundary cases. |

## Current state

- Assignment 2 (A1–A3) was completed and submitted, as confirmed by Hanzila. The report, upload ZIP, and report-builder script were removed from this local directory after submission.
- The ten DSL rules and fifteen examples remain as fixtures for the full project.
- B1 is complete: Aryan ran the bootstrap from a fresh Windows/JDK 17 clone, verified its test, CLI, and Assignment 2 checker, and approved PR #1. Hanzila merged PR #1 into `main` on 2026-12-12.
- The full CEP agent, live GitHub integration, and concurrent workers are later milestones.
- B2 shared contracts and architecture notes merged into `main` through PR #2 at `d03052d` on 2026-12-12.
- Aryan owns B3 immutable telemetry and the B4 run-state repository. Hanzila's B4 rule collection has an open PR.
- B5 is in a draft PR based on B4. Hanzila reviewed B6 locally, pushed it, and opened a draft PR based on B5. Peer review and merge are pending.
- B7 has a draft PR based on B6. C3 passed the local Ollama check and was pushed. Hanzila's first D1 bug report and fix are in a draft PR. Three GitHub Actions runner excerpts are available for C1.
- The handoff records what Aryan can review now and what the team still needs to verify for final delivery.

## Run and submission

From `src/policy/`, run `java PolicyExamplesVerifier.java`. It should end with `PASS: 10 valid rules; 15 matching examples.`

## Next work

Follow the [Aryan handoff](handoff/README.md) starting with B4 review. The first live checkpoint is the C1 GitHub compiler failure, and the second D1 report remains with Aryan.
