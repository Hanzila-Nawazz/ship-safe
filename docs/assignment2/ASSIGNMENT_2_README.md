# Assignment 2 — Deployment Incident Little Language

## What is being submitted

The assignment handout asks us to **code at least ten rules in the selected project's little language**. Our code is the ten `rule ... when ... then ...;` statements in `deployment_rules.dsl`. A little language is code tailored to one problem: here, deciding how an agent responds to a failed build or deployment. It is not a list of English suggestions and it does not have to be written as ten Java methods.

The submission package contains:

1. **`Assignment_2_Report.docx` — presentation report:** cover page, plain-language explanation, all ten coded rules, and verification summary. The handout does not explicitly require a formal report; we include one to make the work easy to assess.
2. **`deployment_rules.dsl` — the required deliverable:** ten named, executable-style rules.
3. **`ASSIGNMENT_2_README.md` — brief source guide:** syntax, fields, actions, and rule purposes.
4. **`assignment2_examples.tsv` — evidence:** one example for every rule and five safety/boundary examples.
5. **`rulesVerifier.java` — optional runnable checker:** checks rule syntax and evaluates the examples using only the Java standard library.

If the LMS permits only one file, upload `Assignment2_Submission.zip`, which contains these five files. If it requests source files individually, upload the report and the `.dsl` file first, followed by the supporting files. The `.dsl` file is the essential course requirement. Check the LMS for any additional instructor-specific instructions before submitting.

## Project connection

These are the first working policy rules for the semester project's secure deployment incident agent. Later, a GitHub Actions adapter will classify build/deployment logs into events. The CEP's ANTLR parser and AST execution engine will read this same rule syntax. The small Java checker here demonstrates the decisions now; it is **not** the final ANTLR implementation or a live GitHub integration.

## How a rule works

```text
rule NETWORK_TIMEOUT priority 70 when kind == "network_timeout" and attempts < 2 then retry(30);
```

Meaning: if the failure is a network timeout and fewer than two retries have already happened, wait 30 seconds and request a retry. Higher-priority matching rules are considered first; equal priorities keep file order. The first match wins. If nothing matches, the checker returns the default `escalate` decision.

An input event has four fields:

| Field | Meaning |
| --- | --- |
| `kind` | Classified failure, such as `network_timeout` or `compilation_error` |
| `stage` | `build`, `test`, `security`, or `deploy` |
| `attempts` | Number of retries already made |
| `knownFlaky` | Whether a test has been explicitly marked flaky |

Conditions use `==` and, for `attempts`, `<`; combine them with `and`. Available decisions are `retry(seconds)`, `propose_fix("java_format")`, `suggest("message")`, and `escalate("message")`. `propose_fix` means prepare a reviewed repair proposal later in the project, not edit a deployment branch immediately.

## The ten rules

| Rule | Failure | Decision |
| --- | --- | --- |
| `MISSING_SECRET` | Required secret unavailable | Escalate to a developer without exposing the secret |
| `DEPENDENCY_VULNERABILITY` | Security finding in a dependency | Escalate for review |
| `PERMISSION_DENIED` | Workflow/repository access failure | Escalate for permission review |
| `DEPLOY_HEALTH_CHECK_FAILED` | New deployment is unhealthy | Escalate for service investigation |
| `NETWORK_TIMEOUT` | Temporary network timeout | Retry, at most twice |
| `API_RATE_LIMIT` | Provider rate limit | Retry with a longer delay, at most twice |
| `KNOWN_FLAKY_TEST` | Approved flaky test failure | Retry once |
| `JAVA_FORMAT_VIOLATION` | Formatter/import order failure | Propose the allowlisted `java_format` fix |
| `COMPILATION_ERROR` | Java compilation failure | Suggest compiler-error investigation |
| `ORDINARY_TEST_FAILURE` | Non-flaky test failure | Suggest reproduction and debugging |

## Run the examples

With Java 17 or newer installed, extract the ZIP into one folder and run:

```text
java rulesVerifier.java
```

Expected final line:

```text
PASS: 10 valid rules; 15 matching examples.
```

In the organized project directory, run the same command from `src/assignment2/`. The checker reads `deployment_rules.dsl` and `assignment2_examples.tsv` from its working directory. It rejects malformed rules, duplicate rule names, unsupported conditions/actions, and retry rules without attempt limits. The examples cover all ten rules, an unknown failure, exhausted retries, and an unapproved flaky-test retry.

## Current boundary

This Assignment 2 package defines and checks policy decisions. The full semester project will add ANTLR parsing, AST execution, real log ingestion, concurrency, repair PR creation, tests, and agent documentation in later milestones.
