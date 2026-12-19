# Secure Deployment Incident Agent - Project Checklist

This is the working plan for the semester project. We will complete **one numbered milestone at a time**. After each milestone, I will explain what changed, show how it was checked, and wait for your review and approval before starting the next one. Check a box only when its review gate is satisfied.

The [directory map](README.md) and [ownership split](TEAM_WORK_PLAN.md) explain where to work. The [Aryan handoff](handoff/README.md) gives the review and integration sequence.

## What we are building

An agent that observes GitHub Actions build/deployment failures, turns logs into structured events, applies rules written in our small deployment language, and takes a bounded action: retry a transient failure, prepare a safe repair PR, or give a developer an evidence-based recommendation. It then checks the result of a retry or merged repair. The course-domain framing is **Defense & Security: protecting the software release pipeline**.

**Course sources:** `docs/course/Semester Project CEP (2).docx` and `docs/course/Assignment # 2 (3) (1).pdf`. The Assignment 2 handout explicitly requires *at least 10 coded rules* in the selected project's little language. It does **not** explicitly require a report, parser, live integration, or a `.dsl` extension. The CEP requires the larger construction work listed below.

**Scope rule:** GitHub Actions is our first real platform. Saved log examples and simulated events make the demo repeatable. Only allowlisted, deterministic fixes may create a repair PR; complex, security-sensitive, or unknown failures go to a developer. No direct push to the deployment branch.

## How review works

For every milestone, I will provide: **(1)** the files/behavior completed, **(2)** a plain-language explanation, **(3)** test or demonstration evidence, and **(4)** any remaining limitations. You will review and explicitly approve that milestone before we move to the next one. If you request changes, we fix that milestone first.

## Part A - Assignment 2 (first submission)

### A1. Fix the language's purpose and vocabulary

**Status:** Approved by user. Design recorded in `docs/assignment2/ASSIGNMENT_2_CONTEXT.md`.

- [x] Define the input event fields needed by rules: failure `kind`, pipeline `stage`, retry `attempts`, and whether a failed test is `knownFlaky`. Keep the values simple and documented.
- [x] Define four actions: `retry(seconds)`, `propose_fix(fixer_name)`, `suggest(message)`, and `escalate(message)`.
- [x] Define one compact rule form, for example: `rule NETWORK_TIMEOUT priority 50 when kind == "network_timeout" and attempts < 2 then retry(60);`. Specify how multiple conditions and rule order work. Unknown failures must escalate by default in the eventual engine.
- **Review gate:** You can read one example rule and explain, without Java knowledge, when it fires and what it does. The vocabulary supports all ten planned cases.

### A2. Write the ten Assignment 2 rules

**Status:** Approved by user. `src/policy/deployment_rules.dsl` contains the ten rules; its content is unchanged after the project-focused folder rename.

- [x] Create one `.dsl` source file with ten distinct, named rules for: network timeout; API rate limit; known flaky test; formatting/import-order failure; compilation failure; ordinary test failure; missing secret; repository permission failure; dependency security finding; failed deployment health check.
- [x] Give retries an attempt limit. Route secrets, permissions, security findings, and health failures to a developer. Only the formatting/import rule may propose a code fix at this stage.
- [x] Avoid overlapping rules that select contradictory actions for the same event; document priority if two rules can match.
- **Review gate:** We count at least ten valid rules and manually inspect the condition and action of each. No rule promises an unsafe or impossible automatic fix.

### A3. Demonstrate and package Assignment 2

**Status:** Completed and submitted, as confirmed by Hanzila. The repository retains the DSL rules, examples, checker, and documentation; the local report and ZIP were removed after submission.

- [x] Add one sample event and expected decision for each of the ten rules, plus an unknown-failure example that should escalate.
- [x] Add a short README explaining what the language is, its syntax, the ten cases, and how the rules fit the final agent. This is supporting explanation, **not a report required by the handout**.
- [x] Check every rule against its sample and review spelling, syntax consistency, and the submission files. A small Java checker was included.
- **Review gate / submission package:** `.dsl` rules, short README, and examples are understandable and ready for the LMS. Confirm any extra LMS instructions separately before uploading. **Stop here for your Assignment 2 approval.**

## Part B - Core CEP implementation

### B1. Establish the Java project and repeatable build

**Status:** Complete. Aryan verified commit `008ca55` from a fresh Windows/JDK 17 clone: clean build with one passing test, expected CLI output, and Assignment 2 checker passing ten rules and fifteen examples. He approved PR #1; Hanzila merged it into `main` on 2026-12-12. See `docs/BUILD.md`.

- [x] Create the Java source/test layout, a checked-in build wrapper/configuration, and commands that work on a teammate's machine without an installed build tool.
- [x] Add ANTLR and a test framework as dependencies; keep secrets and generated build output out of version control.
- [x] Record the one-command build, test, and sample-run instructions.
- **Review gate:** A clean checkout can build and run a minimal test. No deployment credentials are needed.

### B2. Specify architecture, contracts, and test partitions

**Status:** Complete. The architecture, shared contracts, test partitions, and fake-flow tests merged through PR #2 at `d03052d` on 2026-12-12. The shared B2 gate is closed; the team can work in parallel.

- [x] Draw class and data-flow diagrams for log adapter, immutable event, rule parser/AST, decision engine, action executor, and run-state repository.
- [x] Write public-method Javadocs with parameters, returns, exceptions, preconditions, and postconditions. Define expected behavior before implementing each component.
- [x] List black-box equivalence classes and boundary cases for rules, retries, malformed input, recursion, and concurrent events. Write the first tests before the corresponding business logic.
- **Review gate:** Every component has a clear responsibility and interface; tests describe both normal and failure cases.

### B3. Build immutable telemetry and decision values

**Status:** Merged in [PR #10](https://github.com/Hanzila-Nawazz/ship-safe/pull/10). Tests cover immutable telemetry, bounded excerpts, secret masking, and oversized lines.

- [x] Implement event, log excerpt, and decision value objects with validation and defensive copies of mutable inputs/outputs.
- [x] Keep raw log excerpts bounded and remove or mask secret values before storing or showing them.
- [x] Test that callers cannot alter an event or decision after construction.
- **Review gate:** Immutability and no representation exposure are demonstrated by tests.

### B4. Build the rule/run-state ADTs

**Status:** The rule collection and run-state repository merged in [PR #3](https://github.com/Hanzila-Nawazz/ship-safe/pull/3) and [PR #11](https://github.com/Hanzila-Nawazz/ship-safe/pull/11). See the [rule collection](architecture/B4_RULE_COLLECTION.md) and [run-state design](architecture/B8_OPERATIONS_DESIGN.md#2-b4--run-state-repository-adt).

- [x] Implement the rule collection and run-state repository as focused ADTs. Document each abstraction function (AF) and representation invariant (RI).
- [x] Add a private `checkRep()` to each applicable ADT and call `assert checkRep()` at the start and end of its public methods as the CEP requires.
- [x] Test invalid states, ownership of collections, and attempted external mutation.
- **Review gate:** AF/RI are understandable, assertions pass, and white-box tests show no rep exposure.

### B5. Parse the Assignment 2 language with ANTLR

**Status:** Merged in [PR #4](https://github.com/Hanzila-Nawazz/ship-safe/pull/4). The parser reads ten rules and gives line and column diagnostics for invalid policy text. See the [parser evidence](architecture/B5_ANTLR_PARSER.md).

- [x] Turn the accepted A1 syntax into a `.g4` grammar without changing the meaning of the ten submitted rules.
- [x] Build typed AST nodes using a custom ANTLR visitor. Return useful line/column errors for bad syntax without crashing the main application.
- [x] Parse all ten rules and test malformed rules and boundary expressions.
- **Review gate:** The original Assignment 2 file parses into inspectable AST objects; bad input produces controlled diagnostics.

### B6. Execute rules against events

**Status:** Merged in [PR #5](https://github.com/Hanzila-Nawazz/ship-safe/pull/5). All fifteen baseline examples pass through the actual parser and evaluator. See the [test evidence](architecture/B6_TEST_PLAN.md).

- [x] Evaluate AST conditions against structured telemetry; select a deterministic winning rule; produce a decision containing the matched rule and evidence.
- [x] Enforce retry limits and a safe default escalation when nothing matches. Keep evaluation separate from side effects.
- [x] Test each rule with matching and non-matching events, including numeric boundaries and overlapping conditions.
- **Review gate:** All Assignment 2 examples produce their expected decisions through the real parser and evaluator.

### B7. Trace the root cause recursively

**Status:** Merged in [PR #6](https://github.com/Hanzila-Nawazz/ship-safe/pull/6). The [graph tests](architecture/B7_ROOT_CAUSE_PLAN.md) demonstrate recursive diagnosis with bounded depth. The demo presents this through focused tests.

- [x] Model workflow jobs, their outcomes, and their dependencies. Recursively trace upstream failures and explain the candidate paths.
- [x] Define stopping conditions and track visited jobs so that missing data, repeated prerequisites, cycles, and excessive depth are handled safely.
- [x] Test a single failure, a chain, branching and shared dependencies, missing records, and a cycle.
- **Review gate:** The search returns defensible candidates, reports uncertainty, and terminates safely.

### B8. Process simultaneous events safely

**Status:** Merged in [PR #12](https://github.com/Hanzila-Nawazz/ship-safe/pull/12). Tests and the offline CLI demonstrate concurrent processing and duplicate suppression. See the [synchronization strategy](architecture/B8_OPERATIONS_DESIGN.md#3-b8--concurrent-workers-and-shared-state-protection).

- [x] Feed saved/simulated telemetry through multiple Java workers and a thread-safe queue.
- [x] Protect shared run state with a documented synchronization strategy; avoid duplicate actions on the same run.
- [x] Stress-test concurrent updates and explain why the shared state has no data race.
- **Review gate:** Repeatable concurrent tests preserve correct counts/decisions and produce no duplicate repair or retry action.

## Part C - Real integration and agent behavior

### C1. Ingest GitHub Actions failures

**Status:** Merged in [PR #13](https://github.com/Hanzila-Nawazz/ship-safe/pull/13). The read-only CLI check covers the three real demo jobs, including the actual runner diagnostics. See the [demo steps](handoff/DEMO.md#3-read-real-github-actions-failures).

- [x] Read run/job status and log excerpts through a GitHub Actions adapter; normalize recognizable failures into the event fields from A1.
- [x] Keep saved fixture logs for offline tests and demonstrations. Handle missing access, incomplete logs, and unrecognized failures by escalating with evidence.
- **Review gate:** At least one real or recorded GitHub Actions failure travels from log input to a structured event and a rule decision.

### C2. Carry out bounded actions and verify outcomes

**Status:** The guarded executor and repair follow-up merged in [PR #14](https://github.com/Hanzila-Nawazz/ship-safe/pull/14). The offline demo and local HTTP tests cover retry, validation, and follow-up. A controlled live GitHub write and follow-up run still need demonstration.

- [x] Implement retry for eligible transient failures with attempt limits and an audit record.
- [x] Implement one deterministic, allowlisted formatter/import-order fixer on a repair branch; run validation before opening a PR. A merged PR triggers the normal deployment workflow.
- [ ] Observe the next run and mark the incident resolved or escalated. Never auto-apply a speculative code change or expose a secret.
- **Review gate:** Demo a retry, a validated repair PR, and an escalation. Each action is traceable to a rule and its evidence.

### C3. Add AI-assisted recommendations for complex cases

**Status:** Merged in [PR #7](https://github.com/Hanzila-Nawazz/ship-safe/pull/7). The local Ollama smoke test demonstrates evidence-linked advice on a synthetic escalation. The policy decision stays authoritative. See the [recorded result](architecture/C3_INCIDENT_ADVICE.md#local-model-evidence).

- [x] Use a narrowly scoped model adapter to draft a possible cause and developer-facing fix suggestion from sanitized evidence; keep the DSL decision and safety boundary authoritative.
- [x] Record uncertainty and evidence; never let a model response directly execute a repository change.
- [x] Test the adapter with a fake response and demonstrate it with the configured local model.
- **Review gate:** A complex failure receives a useful, evidence-linked recommendation, while an unsafe suggestion cannot become an automatic action.

## Part D - Evidence, teamwork, and final delivery

### D1. Complete the required bug-fix sprint

**Status:** Both bug reports are merged. [PR #8](https://github.com/Hanzila-Nawazz/ship-safe/pull/8) fixed a [diagnosis depth error](evidence/D1_DIAGNOSIS_DEPTH_BUG.md). [PR #15](https://github.com/Hanzila-Nawazz/ship-safe/pull/15) fixed [duplicate action handling](evidence/D1_DOUBLE_CLAIM_BUG.md).

- [x] Identify two non-trivial baseline bugs found during development. For each, preserve the failing input/test, runtime assertion or diagnostic, localization reasoning, code fix, and passing regression test.
- **Review gate:** Two short bug logs let a reviewer reproduce the problem and verify the fix.

### D2. Integrate and test end to end

**Status:** The CLI and integration tests merged in [PR #16](https://github.com/Hanzila-Nawazz/ship-safe/pull/16). The clean build, offline operation flow, and live read-only path are covered in the [demo runbook](handoff/DEMO.md).

- [x] Test log/event ingestion → parsing → AST evaluation → action → follow-up state, including invalid DSL, unknown log, failed repair validation, and repeated concurrent events.
- [x] Run the complete automated test suite and a clean offline demo. Check that public Javadocs, assertions, and safe defaults remain consistent.
- **Review gate:** Core scenarios work from a clean checkout and failure cases end in a controlled escalation.

### D3. Prepare grading evidence and presentation

**Status:** The [CEP evidence map](handoff/CEP_EVIDENCE.md) and [demo runbook](handoff/DEMO.md) are ready for the joint rehearsal. Record the final submitted commit and demo evidence after review.

- [x] Maintain `feature/*` and `bugfix/*` branches, atomic commits, merged PRs, and documented peer reviews throughout implementation.
- [x] Write a concise CEP mapping that links each rubric requirement to its code, tests, diagrams, or Git evidence. Prepare architecture and user documentation. The [project report](report/ShipSafe_Project_Report.pdf) contains the CEP mapping and UML.
- [ ] Rehearse a live demo: ten DSL rules, syntax-error recovery, recursive diagnosis, simultaneous events, safe repair PR, and complex-case escalation. Prepare each teammate to explain their own work in the viva.
- **Final review gate:** Every CEP checkpoint has inspectable evidence, the demo is reproducible, and the team can explain both design choices and limitations.

## Progress

- [x] Part A approved and Assignment 2 submitted
- [x] Part B implemented, reviewed, and merged
- [ ] Part C final demo complete
- [ ] Part D approved and final project ready

Final CLI polish and regressions:

- [x] Parse supplied policy files with line/column diagnostics and nonzero error status.
- [x] Simulate a fixed-seed event stream with three workers and print decisions and counts.
- [x] Demonstrate recursive diagnosis and preserve the offline operations demo.
- [x] Create the shaded jar in the default build.
- [x] Preserve failing baseline assertions and passing regressions in [D1 evidence](evidence/).
- [x] Document ADT invariants and shared-state synchronization in [thread safety](architecture/THREAD_SAFETY.md).
- [x] Build and run the shaded jar.
- [x] Run the final clean verification command. Output is saved in [verify.txt](evidence/runs/verify.txt).
- [ ] Run a controlled live GitHub write and follow-up demonstration.
- [ ] Complete joint rehearsal and viva.

The final suite contains 119 tests, including two optional model smoke tests. All five new regressions pass. PRs #1 through #17 are merged, with peer reviews recorded for all except #2 and #17.
