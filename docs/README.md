# Project Directory and Status

## Purpose

We are building a secure deployment incident agent for the SE314 semester project. It will observe GitHub Actions failures, turn them into structured events, evaluate rules written in our little language, and either retry, propose a safe repair, suggest a fix, or escalate to a developer. Assignment 2 is the first finished piece: ten rules and a small checker.

## Where everything lives

| Path | Purpose |
| --- | --- |
| `docs/course/Semester Project CEP (2).docx` | Instructor's full project requirements and grading checkpoints. Read this before deciding whether the final project is complete. |
| `docs/course/Assignment # 2 (3) (1).pdf` | Assignment 2 handout. Its explicit task is to code at least ten rules in the project's little language. |
| `docs/PROJECT_CHECKLIST.md` | Milestones, acceptance checks, and approval gates for the whole project. This is the primary progress tracker. |
| `docs/TEAM_WORK_PLAN.md` | Independent work split for Hanzila and Aryan after shared interfaces are agreed. |
| `docs/assignment2/ASSIGNMENT_2_CONTEXT.md` | Design decisions, DSL vocabulary, status, audit history, and handoff notes. |
| `docs/assignment2/ASSIGNMENT_2_README.md` | Plain-language guide included in the Assignment 2 ZIP. |
| `docs/assignment2/Assignment_2_Report.docx` | User-edited Word report with cover page, explanation, and all ten rules. This is the authoritative report. |
| `src/assignment2/deployment_rules.dsl` | The ten coded rules; the central Assignment 2 requirement and the policy input for the future agent. |
| `src/assignment2/rulesVerifier.java` | Small Java checker that parses this limited rule syntax and checks expected decisions. It is not the final ANTLR parser. |
| `src/assignment2/assignment2_examples.tsv` | Fifteen sample events and expected outcomes: ten rule cases and five safety/boundary cases. |
| `src/tools/build_assignment2_report.py` | Original report generator. It refuses to overwrite the user-edited report and does not reproduce all of the user's later Word edits. It is not application code. |
| `submission/Assignment2_Submission.zip` | Flat, self-contained upload package containing the current report, DSL, README, examples, and checker. |

## Current state

- A1 language design and A2 ten rules were reviewed and approved.
- A3 package is built and audited: ten rules and fifteen examples pass from a fresh ZIP extraction. A3 user approval, a visual Word-page check, and the LMS upload are not recorded as complete.
- The report contains the exact ten statements from the DSL file. Its cover includes Hanzila Nawaz (501867) and Aryan Zia (505899).
- The full CEP system has **not** been implemented. There is no Git repository in this directory yet, so the required branch, PR, and peer-review history has not started.

## Run and submission

From `src/assignment2/`, run `java rulesVerifier.java`. It should end with `PASS: 10 valid rules; 15 matching examples.` The same command works after extracting the ZIP because its files are placed together.

The Word report was edited directly by the user. If it or another included file changes, rebuild the ZIP and rerun the checker before uploading. Do not run the original report generator over the edited report.

## Next work

After A3 is approved and submitted, complete B1 (Java project and Git setup) and B2 (shared architecture, contracts, and tests). Then Hanzila and Aryan can develop the two lanes in `docs/TEAM_WORK_PLAN.md` simultaneously. At each milestone, explain the changes, show test evidence, and wait for the user's approval before moving to the next milestone.
