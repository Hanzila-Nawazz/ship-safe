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
| `docs/TEAM_WORK_PLAN.md` | Independent work split for Hanzila and Aryan after shared interfaces are agreed. |
| `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Java 17/Maven build and checked-in wrapper so teammates use the same command. |
| `.gitignore`, `.gitattributes` | Keep generated/secret files out of Git and preserve wrapper script line endings. |
| `src/main/java/edu/nust/seecs/shipsafe/ShipSafe.java` | Minimal command-line entry point for the B1 build; full agent behavior comes later. |
| `src/test/java/edu/nust/seecs/shipsafe/PolicyResourceTest.java` | First JUnit test; verifies the ten submitted rules are packaged for the application. |
| `src/main/java/edu/nust/seecs/shipsafe/core/` | Draft B2 `FailureEvent`, `Decision`, typed `Action`, `FailureSource`, and `RuleEngine` contracts. |
| `src/test/java/edu/nust/seecs/shipsafe/core/ContractFlowTest.java` | Fake source/engine handoff and basic invalid-value tests for B2. |
| `docs/assignment2/ASSIGNMENT_2_CONTEXT.md` | Design decisions, DSL vocabulary, status, audit history, and handoff notes. |
| `docs/assignment2/ASSIGNMENT_2_README.md` | Plain-language guide to the submitted rule language; retained for the final project. |
| `src/assignment2/deployment_rules.dsl` | The ten coded rules; the central Assignment 2 requirement and the policy input for the future agent. |
| `src/assignment2/rulesVerifier.java` | Small Java checker that parses this limited rule syntax and checks expected decisions. It is not the final ANTLR parser. |
| `src/assignment2/assignment2_examples.tsv` | Fifteen sample events and expected outcomes: ten rule cases and five safety/boundary cases. |

## Current state

- Assignment 2 (A1–A3) was completed and submitted, as confirmed by Hanzila. The report, upload ZIP, and report-builder script were removed from this local directory after submission.
- The ten DSL rules and fifteen examples remain as fixtures for the full project.
- Git is initialized and `feature/project-bootstrap` has been committed and pushed to the shared GitHub repository. B1's Java build and first test pass both in the agent session and Hanzila's own terminal. Aryan's fresh-clone build, pull-request review, and Hanzila's milestone approval remain.
- The full CEP agent, ANTLR parser, GitHub integration, and concurrent workers have not been implemented.
- B2 shared contracts and architecture notes are drafted on `feature/architecture-contracts`; the fake-flow test passes. Hanzila reviewed the draft on 2026-12-11. Aryan's contract review, commit/push, and final B2 closure remain pending.

## Run and submission

From `src/assignment2/`, run `java rulesVerifier.java`. It should end with `PASS: 10 valid rules; 15 matching examples.`

## Next work

Next, have Aryan clone the pushed B1 branch, run the documented build, and review the bootstrap PR. Hanzila and Aryan then review the draft B2 contracts before Hanzila approves B2. The two lanes in `docs/TEAM_WORK_PLAN.md` can proceed simultaneously after shared contracts are agreed. At each milestone, explain the changes, show test evidence, and wait for the user's approval before moving to the next milestone.
