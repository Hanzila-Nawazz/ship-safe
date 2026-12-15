# Two-Person Development Plan

This is the proposed ownership split for the semester project after Assignment 2. Hanzila and Aryan can work in parallel **after B1 and B2 establish the same build and shared interfaces**. Each person owns separate source files and tests; each reviews the other's pull requests.

## Shared start: B1 and B2

1. **B1 complete: repeatable Java build verified by both teammates.** Aryan ran the test, CLI, and Assignment 2 checker from a fresh Windows/JDK 17 clone and approved PR #1. Hanzila merged it into `main`. Exact build commands are in `docs/BUILD.md`.
2. **B2 architecture and public contracts are merged.** PR #2 merged at `d03052d`. `docs/architecture/B2_ARCHITECTURE.md` records the handoff: a `FailureEvent` produced by monitoring, a `Decision` produced by policy evaluation, and `RuleEngine.evaluate(FailureEvent)`. The event carries the four Assignment 2 rule fields (`kind`, `stage`, `attempts`, `knownFlaky`) and identifiers/evidence needed for tracking a run. The decision identifies the matched rule, typed action, and supporting reason.
3. **The B2 contract test supports parallel work.** `ContractFlowTest` proves a fake source and fake rule engine exchange values without GitHub or ANTLR. Hanzila can evaluate saved events without GitHub; Aryan can feed events to a fake rule engine without waiting for ANTLR. Any later change to the shared contract needs both people to review it.

## Parallel ownership after B2

| Hanzila: policy and diagnosis | Aryan: telemetry and operations |
| --- | --- |
| Own the rule collection ADT, ANTLR `.g4` grammar, parser, AST, syntax-error handling, and evaluator (B4 policy portion, B5, B6). | Own immutable event/log values, run-state ADT, defensive copies, and invariant checks (B3, B4 state portion). |
| Own recursive workflow root-cause search and its termination tests (B7). | Own concurrent event workers, shared-state synchronization, and race tests (B8). |
| Own evidence-based AI suggestion adapter for complex cases; AI suggestions never execute code changes (C3). | Own GitHub Actions log adapter, normalization, retry, validated repair branch/PR action, and follow-up run observation (C1, C2). |
| Maintain tests, Javadocs, AF/RI documentation, and an evidence note for policy/diagnosis changes. | Maintain tests, Javadocs, AF/RI documentation, and an evidence note for telemetry/operations changes. |

The interface between lanes stays simple: **Aryan's adapter creates a `FailureEvent`; Hanzila's engine returns a `Decision`; Aryan's executor carries out only the allowed action.** The parser and evaluator never call GitHub directly. The GitHub adapter and action executor do not interpret DSL text.

## Branches and reviews

- Hanzila uses focused `feature/policy-*` and `bugfix/policy-*` branches. Aryan uses `feature/telemetry-*`, `feature/github-*`, and matching bugfix branches.
- Each feature PR includes the behavior, tests, and relevant Javadoc/diagram update. The other teammate reviews it before merge. Keep commits small enough to explain in the viva.
- Do not edit the same source package in two branches at once. Change a shared model or interface only through a small, reviewed contract PR.
- Each person contributes one of the two required non-trivial bug-fix logs with reproduction, assertion/diagnosis, fix, and regression test (D1).

## Integration and final evidence

- At the end of each parallel milestone, run the shared build and contract tests. Merge the smaller, reviewed PR first, then rebase and test the other branch before its merge.
- Both teammates own end-to-end testing (D2), rubric mapping, documentation review, and demo/viva preparation (D3). Hanzila explains the language and diagnosis path; Aryan explains telemetry, concurrency, and controlled actions. Both should understand the full event-to-action flow.
- The existing Assignment 2 rules and fifteen examples remain shared acceptance fixtures. The final ANTLR engine must pass them unchanged unless both teammates approve and document a rule-language revision.

## Current parallel work

Aryan owns B3 immutable telemetry and the separate B4 run-state repository. Hanzila's B4 rule collection has an open PR. B5, B6, B7, and D1 have draft PRs, and the C3 branch was pushed after its local Ollama verification. Peer review and merge proceed B4 → B5 → B6 → B7 → C3 → D1. The [handoff](handoff/README.md) records the branch baselines and walks Aryan through review, live ingestion, controlled actions, and final evidence. The [CEP evidence map](handoff/CEP_EVIDENCE.md) also identifies the remaining shared work and Aryan's second D1 report.
