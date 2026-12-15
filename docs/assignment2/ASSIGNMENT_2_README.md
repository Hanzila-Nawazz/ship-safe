# Assignment 2 — Deployment Incident Little Language

## Assignment 2 result

Assignment 2 was completed and submitted. The handout asked us to **code at least ten rules in the selected project's little language**. Our code is the ten `rule ... when ... then ...;` statements now kept in `src/policy/deployment_rules.dsl`. A little language is code tailored to one problem: here, deciding how an agent responds to a failed build or deployment.

The repository retains three parts for reuse in the semester project:

1. **`src/policy/deployment_rules.dsl`:** ten named rules.
2. **`src/policy/policy_examples.tsv`:** one example for every rule and five safety/boundary examples.
3. **`src/policy/PolicyExamplesVerifier.java`:** a small Java checker for syntax and expected decisions.

The Word report and upload ZIP were removed from this local directory after submission.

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

With Java 17 or newer installed, open a terminal in `src/policy/` and run:

```text
java PolicyExamplesVerifier.java
```

Expected final line:

```text
PASS: 10 valid rules; 15 matching examples.
```

The checker reads `deployment_rules.dsl` and `policy_examples.tsv` from its working directory. It rejects malformed rules, duplicate rule names, unsupported conditions/actions, and retry rules without attempt limits. The examples cover all ten rules, an unknown failure, exhausted retries, and an unapproved flaky-test retry.

## Current boundary

This Assignment 2 package defines the policy baseline. The B5 parser and B6 evaluator use the same rule file and pass the fifteen baseline examples on the B6 branch. The [project checklist](../PROJECT_CHECKLIST.md) tracks live log ingestion, concurrency, and repair PR creation.
