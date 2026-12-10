# Assignment 2 — Working Context and DSL Design

This file records the decisions behind Assignment 2 so a teammate or another agent can continue without reconstructing the conversation. It will be updated as each milestone is completed. The implementation checklist is in `docs/PROJECT_CHECKLIST.md`.

## Current status

- **Milestone:** A1 and A2 approved. A3 package includes a Word report and ten rules; Java checker passes 10 rules and 15 examples. Awaiting user review; LMS upload has not been done.
- **Report:** `docs/assignment2/Assignment_2_Report.docx` was edited in Word by the user after its first generation. It is the authoritative version and includes Hanzila Nawaz (501867) and Aryan Zia (505899). `src/tools/build_assignment2_report.py` is the original generator and does not reproduce those edits; do not run it over the current report. Structural checks confirmed the cover details, all ten exact DSL statements, Times New Roman 12-point body and 13-point headings, a cover page break, and page borders. Page-by-page visual rendering was unavailable in this environment: the bundled LibreOffice executable is absent, the installed Word COM automation failed to start, and the computer-use kernel failed to initialize. The user should check pagination and border appearance in Word before upload.
- **Checker filename:** The user renamed the runnable helper to `src/assignment2/rulesVerifier.java`. Run `java rulesVerifier.java` from `src/assignment2/` or from an extracted submission ZIP. Keep this name consistent in the README, report, and ZIP.
- **2026-12-06 submission audit:** The ZIP was rebuilt after the user's Word and checker edits. It contains exactly the current report, DSL file, README, examples, and `rulesVerifier.java`. The archive passed integrity and file-hash comparison; the included checker passed from a fresh extraction with 10 rules and 15 examples. The report contains all ten exact DSL statements, both students' details, the page-border setting, Times New Roman 12-point body and 13-point heading styles. A final visual check in Word and the LMS upload remain with the user.
- **2026-12-10 directory organization:** Course handouts and all project/assignment documentation are under `docs/`; the DSL, Java checker, examples, and original report-builder script are under `src/`; the flat upload ZIP is under `submission/`. See `docs/README.md` for every file's purpose and `docs/TEAM_WORK_PLAN.md` for the two-person split. The ZIP was rebuilt with the same flat internal filenames after the move. This directory still has no Git repository, so B1 must establish Git before team PR work.
- **Immediate deliverable:** At least ten coded rules in the project's little language. The assignment handout does not explicitly require a formal report, parser, live GitHub connection, or a particular file extension.
- **Time focus:** Finish the Assignment 2 package before expanding the full semester project.
- **Sources:** `docs/course/Assignment # 2 (3) (1).pdf` and `docs/course/Semester Project CEP (2).docx`.

## Project connection

The semester project is a secure deployment incident agent. The first integration target will be GitHub Actions. Later, an adapter will read failed build/deployment logs and convert them into the structured event below. The DSL rules decide whether the agent retries, proposes an allowlisted repair, suggests a fix, or escalates. The CEP requires an ANTLR grammar, AST, execution engine, immutable telemetry, ADTs, recursion, concurrency, tests, and documented teamwork; Assignment 2 provides the rules that this later engine will execute.

The domain framing is **Defense & Security: protecting the software release pipeline**. The idea was submitted and accepted according to the user. We will not promise generic support for every deployment platform in version one.

## A1 decision: event vocabulary

A rule receives **one failure event**. Log interpretation happens before rule evaluation; the rules do not need to parse raw, inconsistent log text themselves.

| Field | Type | Meaning |
| --- | --- | --- |
| `kind` | string | Normalized failure category. The ten initial categories are listed below. |
| `stage` | string | Pipeline phase: `build`, `test`, `security`, or `deploy`. |
| `attempts` | non-negative integer | Number of retry attempts already made for this failure. Zero means none. |
| `knownFlaky` | boolean | `true` only when the failing test is explicitly recorded as flaky; otherwise `false`. |

Initial `kind` values: `network_timeout`, `api_rate_limit`, `flaky_test`, `format_violation`, `compilation_error`, `test_failure`, `missing_secret`, `permission_denied`, `dependency_vulnerability`, `health_check_failure`. The later log adapter must either produce one of these values or an unknown value that leads to escalation.

Example event, for understanding the rule language (the Assignment 2 handout does not require JSON as an input format):

```json
{"kind":"network_timeout","stage":"build","attempts":0,"knownFlaky":false}
```

## A1 decision: rule syntax

Use an **external DSL** stored in a plain UTF-8 `.dsl` file. One rule has this shape:

```text
rule RULE_NAME priority 50 when kind == "network_timeout" and attempts < 2 then retry(60);
```

- `rule`, `priority`, `when`, `and`, and `then` are lowercase keywords; each rule ends with `;`.
- `RULE_NAME` is a unique uppercase name using letters, digits, and underscores, beginning with a letter.
- `priority` is a non-negative integer. Evaluate higher priorities first; for a tie, use source-file order. The first matching rule wins.
- A condition compares a field to a literal. Use `==` for string, boolean, or integer equality; use `<` only for `attempts` and an integer. Join multiple conditions with `and`. Version one has no `or`, parentheses, or arbitrary code.
- Strings use double quotes; booleans are `true` or `false`; integers are decimal and non-negative. Rule names and keywords are case-sensitive.
- A rule is invalid if it uses an unknown field, a mismatched literal type, an unsupported operator, or an unsupported action. The later parser will report the error with a line and column instead of crashing.

### Allowed actions

| Action | Decision meaning | Limits |
| --- | --- | --- |
| `retry(seconds)` | Try the failed run/job again after a delay. | `seconds` is a positive integer. Retry rules must include an `attempts` limit. |
| `propose_fix("fixer_name")` | Ask an allowlisted fixer to prepare a validated repair branch/PR. | The first and only planned fixer is `java_format`; the action never directly pushes to the deployment branch. |
| `suggest("message")` | Give a developer a concrete next diagnostic or fix to consider. | Text is advice, not automatically executed. |
| `escalate("message")` | Flag the failure for developer attention. | Used for secrets, permissions, security, failed health checks, and unknown cases. |

The DSL describes a **decision**, not direct shell commands or unrestricted repository access. If no rule matches, the future engine produces an escalation decision. A retry that has reached its attempt limit also falls through to escalation rather than retrying forever.

## A1 coverage check for the ten planned rules

| Failure case | Fields needed | Intended action |
| --- | --- | --- |
| Network timeout | `kind`, `attempts` | Bounded retry |
| API rate limit | `kind`, `attempts` | Bounded delayed retry |
| Known flaky test | `kind`, `knownFlaky`, `attempts` | Bounded retry |
| Formatting/import-order failure | `kind`, `stage` | Propose `java_format` repair |
| Compilation error | `kind` | Suggest developer diagnosis |
| Ordinary test failure | `kind` | Suggest developer diagnosis |
| Missing secret | `kind` | Escalate without showing or inventing a secret |
| Repository permission failure | `kind` | Escalate |
| Dependency security finding | `kind` | Escalate |
| Failed deployment health check | `kind`, `stage` | Escalate |

Every row is expressed in `src/assignment2/deployment_rules.dsl`. A3 added the examples and prepared `submission/Assignment2_Submission.zip`; user approval and LMS upload remain open.

## Review and next action

**A3 review question:** Does the package make clear that `deployment_rules.dsl` is the Assignment 2 source code, and do the fifteen runnable examples show sensible decisions? Once the user approves A3, mark Part A approved and submitted only after the actual LMS submission is confirmed. The ANTLR parser and full action engine are later CEP milestones.
