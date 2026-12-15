# Secure Deployment Incident Agent — Project Checklist

This is the working plan for the semester project. We will complete **one numbered milestone at a time**. After each milestone, I will explain what changed, show how it was checked, and wait for your review and approval before starting the next one. Check a box only when its review gate is satisfied.

The [directory map](README.md) and [ownership split](TEAM_WORK_PLAN.md) explain where to work. The [Aryan handoff](handoff/README.md) gives the review and integration sequence.

## What we are building

An agent that observes GitHub Actions build/deployment failures, turns logs into structured events, applies rules written in our small deployment language, and takes a bounded action: retry a transient failure, prepare a safe repair PR, or give a developer an evidence-based recommendation. It then checks the result of a retry or merged repair. The course-domain framing is **Defense & Security: protecting the software release pipeline**.

**Course sources:** `docs/course/Semester Project CEP (2).docx` and `docs/course/Assignment # 2 (3) (1).pdf`. The Assignment 2 handout explicitly requires *at least 10 coded rules* in the selected project's little language. It does **not** explicitly require a report, parser, live integration, or a `.dsl` extension. The CEP requires the larger construction work listed below.

**Scope rule:** GitHub Actions is our first real platform. Saved log examples and simulated events make the demo repeatable. Only allowlisted, deterministic fixes may create a repair PR; complex, security-sensitive, or unknown failures go to a developer. No direct push to the deployment branch.

## How review works

For every milestone, I will provide: **(1)** the files/behavior completed, **(2)** a plain-language explanation, **(3)** test or demonstration evidence, and **(4)** any remaining limitations. You will review and explicitly approve that milestone before we move to the next one. If you request changes, we fix that milestone first.

## Part A — Assignment 2 (first submission)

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

## Part B — Core CEP implementation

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

- [ ] Implement event, log excerpt, and decision value objects with validation and defensive copies of mutable inputs/outputs.
- [ ] Keep raw log excerpts bounded and remove or mask secret values before storing or showing them.
- [ ] Test that callers cannot alter an event or decision after construction.
- **Review gate:** Immutability and no representation exposure are demonstrated by tests.

### B4. Build the rule/run-state ADTs

**Status:** Hanzila's rule collection and tests have an open PR from `feature/policy-rule-adt`. Aryan owns the separate run-state repository. Keep the overall B4 boxes open until both ADTs meet the review gate.

- [ ] Implement the rule collection and run-state repository as focused ADTs. Document each abstraction function (AF) and representation invariant (RI).
- [ ] Add a private `checkRep()` to each applicable ADT and call `assert checkRep()` at the start and end of its public methods as the CEP requires.
- [ ] Test invalid states, ownership of collections, and attempted external mutation.
- **Review gate:** AF/RI are understandable, assertions pass, and white-box tests show no rep exposure.

### B5. Parse the Assignment 2 language with ANTLR

**Status:** Implemented on `feature/policy-antlr-parser` with a draft PR based on B4. All ten submitted rules parse, malformed input yields line and column diagnostics, and the clean build passed 15 tests with assertions enabled. See [B5 parser evidence](architecture/B5_ANTLR_PARSER.md). Peer review and merge are pending.

- [ ] Turn the accepted A1 syntax into a `.g4` grammar without changing the meaning of the ten submitted rules.
- [ ] Build typed AST nodes using a custom ANTLR visitor. Return useful line/column errors for bad syntax without crashing the main application.
- [ ] Parse all ten rules and test malformed rules and boundary expressions.
- **Review gate:** The original Assignment 2 file parses into inspectable AST objects; bad input produces controlled diagnostics.

### B6. Execute rules against events

**Status:** Implemented and tested on `feature/policy-rule-engine`, based on B5. Hanzila reviewed the milestone, pushed the branch, and opened a draft PR. All 15 baseline examples pass through the real parser and evaluator. The clean build passed 21 tests with assertions enabled. See [B6 test evidence](architecture/B6_TEST_PLAN.md). Peer review and merge are pending.

- [ ] Evaluate AST conditions against structured telemetry; select a deterministic winning rule; produce a decision containing the matched rule and evidence.
- [ ] Enforce retry limits and a safe default escalation when nothing matches. Keep evaluation separate from side effects.
- [ ] Test each rule with matching and non-matching events, including numeric boundaries and overlapping conditions.
- **Review gate:** All Assignment 2 examples produce their expected decisions through the real parser and evaluator.

### B7. Trace the root cause recursively

**Status:** Implemented and tested on `feature/policy-root-cause`, with a draft PR based on B6. The B7 clean build passed 30 tests with assertions enabled. See the [B7 design and tests](architecture/B7_ROOT_CAUSE_PLAN.md).

- [ ] Model workflow jobs, their outcomes, and their dependencies. Recursively trace upstream failures and explain the candidate paths.
- [ ] Define stopping conditions and track visited jobs so that missing data, repeated prerequisites, cycles, and excessive depth are handled safely.
- [ ] Test a single failure, a chain, branching and shared dependencies, missing records, and a cycle.
- **Review gate:** The search returns defensible candidates, reports uncertainty, and terminates safely.

### B8. Process simultaneous events safely

- [ ] Feed saved/simulated telemetry through multiple Java workers and a thread-safe queue.
- [ ] Protect shared run state with a documented synchronization strategy; avoid duplicate actions on the same run.
- [ ] Stress-test concurrent updates and explain why the shared state has no data race.
- **Review gate:** Repeatable concurrent tests preserve correct counts/decisions and produce no duplicate repair or retry action.

## Part C — Real integration and agent behavior

### C1. Ingest GitHub Actions failures

**Status:** Three real runner excerpts from deliberately triggered failures are saved as [test fixtures](../src/test/resources/github-actions/demo-failures/README.md). Live ingestion and automated recognition are pending.

- [ ] Read run/job status and log excerpts through a GitHub Actions adapter; normalize recognizable failures into the event fields from A1.
- [ ] Keep saved fixture logs for offline tests and demonstrations. Handle missing access, incomplete logs, and unrecognized failures by escalating with evidence.
- **Review gate:** At least one real or recorded GitHub Actions failure travels from log input to a structured event and a rule decision.

### C2. Carry out bounded actions and verify outcomes

- [ ] Implement retry for eligible transient failures with attempt limits and an audit record.
- [ ] Implement one deterministic, allowlisted formatter/import-order fixer on a repair branch; run validation before opening a PR. A merged PR triggers the normal deployment workflow.
- [ ] Observe the next run and mark the incident resolved or escalated. Never auto-apply a speculative code change or expose a secret.
- **Review gate:** Demo a retry, a validated repair PR, and an escalation. Each action is traceable to a rule and its evidence.

### C3. Add AI-assisted recommendations for complex cases

**Status:** Implemented and verified with the installed Ollama model on `feature/policy-ai-advice`. The Maven suite passed 40 tests with assertions enabled, including the local model smoke test. The hosted OpenAI check was skipped. The branch was pushed at `3600a36` and awaits peer review. See the [C3 evidence](architecture/C3_INCIDENT_ADVICE.md#local-model-evidence).

- [ ] Use a narrowly scoped model adapter to draft a possible cause and developer-facing fix suggestion from sanitized evidence; keep the DSL decision and safety boundary authoritative.
- [ ] Record uncertainty and evidence; never let a model response directly execute a repository change.
- [ ] Test the adapter with a fake response and demonstrate it with the configured local model.
- **Review gate:** A complex failure receives a useful, evidence-linked recommendation, while an unsafe suggestion cannot become an automatic action.

## Part D — Evidence, teamwork, and final delivery

### D1. Complete the required bug-fix sprint

**Status:** Hanzila pushed `bugfix/policy-diagnosis-depth` at `9c4dbc5` and opened a draft PR. The [first bug report](evidence/D1_DIAGNOSIS_DEPTH_BUG.md) includes the failing assertion, diagnosis, fix, and passing regression. Review and Aryan's second report are pending.

- [ ] Identify two non-trivial baseline bugs found during development. For each, preserve the failing input/test, runtime assertion or diagnostic, localization reasoning, code fix, and passing regression test.
- **Review gate:** Two short bug logs let a reviewer reproduce the problem and verify the fix.

### D2. Integrate and test end to end

**Status:** A [policy and diagnosis runbook](handoff/DEMO.md) is ready and the current clean suite passed. Full integration and the final CLI demo remain pending.

- [ ] Test log/event ingestion → parsing → AST evaluation → action → follow-up state, including invalid DSL, unknown log, failed repair validation, and repeated concurrent events.
- [ ] Run the complete automated test suite and a clean offline demo. Check that public Javadocs, assertions, and safe defaults remain consistent.
- **Review gate:** Core scenarios work from a clean checkout and failure cases end in a controlled escalation.

### D3. Prepare grading evidence and presentation

**Status:** The [CEP evidence map](handoff/CEP_EVIDENCE.md) links the current code, tests, and design evidence to the rubric. The [handoff](handoff/README.md) lists remaining verification and review steps. Final evidence, integrated demo rehearsal, and viva preparation remain shared work.

- [ ] Maintain `feature/*` and `bugfix/*` branches, atomic commits, merged PRs, and documented peer reviews throughout implementation.
- [ ] Write a concise CEP mapping that links each rubric requirement to its code, tests, diagrams, or Git evidence. Prepare architecture and user documentation.
- [ ] Rehearse a live demo: ten DSL rules, syntax-error recovery, recursive diagnosis, simultaneous events, safe repair PR, and complex-case escalation. Prepare each teammate to explain their own work in the viva.
- **Final review gate:** Every CEP checkpoint has inspectable evidence, the demo is reproducible, and the team can explain both design choices and limitations.

## Progress

- [x] Part A approved and Assignment 2 submitted
- [ ] Part B approved
- [ ] Part C approved
- [ ] Part D approved and final project ready

**Current policy review order: B4 → B5 → B6 → B7 → C3 → D1.** Assignment 2, B1, and B2 are complete. Hanzila's implementation and first bug report are pushed for peer review. His policy demo and grading handoff are documented. Aryan's next product checkpoint is C1 reading a failed GitHub Actions job and displaying its decision. Both teammates still own the final integration and delivery checks.
