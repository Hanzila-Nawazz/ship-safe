# Assignment 2 — Working Context and DSL Design

This file records the decisions behind Assignment 2 so a teammate or another agent can continue without reconstructing the conversation. It will be updated as each milestone is completed. The implementation checklist is in `docs/PROJECT_CHECKLIST.md`.

## Current status

- **Milestone:** A1–A3 completed. Hanzila confirmed Assignment 2 was submitted. The ten DSL rules, fifteen examples, Java checker, and design notes remain for the full project.
- **Report history:** A Word report with Hanzila Nawaz (501867) and Aryan Zia (505899) was prepared and audited. The user later removed the local report, ZIP, and original report-builder script. They are not current repository files.
- **Checker filename:** The runnable helper is now `src/policy/PolicyExamplesVerifier.java`. Run `java PolicyExamplesVerifier.java` from `src/policy/`.
- **2026-12-06 historical audit:** Before the local report and ZIP were removed, the package passed integrity and file-hash checks; its checker passed 10 rules and 15 examples. The report contained all ten exact DSL statements.
- **2026-12-10 directory organization:** Course handouts and project documentation were moved under `docs/`, and the DSL, checker, and examples under `src/`. The user subsequently removed the local report, ZIP, and report-builder script. See `docs/README.md` for the current file map and `docs/TEAM_WORK_PLAN.md` for the two-person split.
- **2026-12-10 project state:** The B1 Java/Maven build and first JUnit test pass. Hanzila committed and pushed `feature/project-bootstrap` and confirmed the build in his own terminal. Aryan's fresh-clone run, reviewed PR, and Hanzila's B1 approval remain.
- **Assignment requirement:** At least ten coded rules in the project's little language. The handout did not explicitly require a formal report, parser, live GitHub connection, or a particular file extension.
- **2026-12-12 project update:** Aryan verified the B1 build, CLI, and Assignment 2 checker from a fresh Windows/JDK 17 clone, approved PR #1, and Hanzila merged it into `main`.
- **Current focus:** B2 shared contracts merged through PR #2 at `d03052d`. Hanzila's B4 rule collection has an open PR; B5 ANTLR parsing is implemented on a separate branch awaiting review. Aryan is starting B3 telemetry. See `docs/PROJECT_CHECKLIST.md` for the current gates.
- **B1 reuse:** The original rules now live at `src/policy/deployment_rules.dsl` with unchanged content. Maven packages them as `policies/deployment_rules.dsl` so the Java app and its tests can load the same submitted rule set. The renamed standalone checker and fifteen examples still run independently.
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

Every row is expressed in `src/policy/deployment_rules.dsl`. The fifteen examples in `src/policy/policy_examples.tsv` remain as acceptance cases for the final ANTLR engine.

## Review and next action

**Next project step:** Complete review of Hanzila's B4 PR and B5 parser milestone. After B4 merges, update the B5 branch against `main`, rerun its tests, and open a separate B5 PR for Aryan's review. The submitted ten rules and fifteen examples remain unchanged for B6 acceptance.
