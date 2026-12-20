# B2 Architecture and Shared Contracts

## Purpose and review status

This is the handoff design for ShipSafe. B1 supplies a repeatable Java build and was verified by Aryan from a fresh clone before PR #1 merged. B2 gives Hanzila's policy work and Aryan's telemetry/operations work a common language. B2 merged through PR #2 at `d03052d` on 2026-12-12; its shared-contract review gate is complete.

The first real input is a failed GitHub Actions job. Saved fixtures provide a repeatable offline demo. One input becomes one normalized `FailureEvent`; the DSL engine returns one `Decision`. Only the action executor may perform an external action. AI-assisted diagnosis may add developer advice for complex failures, but it may not replace the DSL decision or trigger a retry or repair.

## Data flow

```mermaid
flowchart LR
    GH[GitHub Actions run and job logs] --> SRC[FailureSource adapter]
    FX[Saved fixture] --> SRC
    SRC --> EV[FailureEvent]
    DSL[deployment_rules.dsl] --> PAR[ANTLR parser and AST]
    PAR --> ENG[RuleEngine]
    EV --> Q[FailureEventQueue]
    Q --> W[IncidentWorkerPool]
    W --> ENG
    ENG --> DEC[Decision with typed Action]
    DEC --> EX[Action executor]
    EV --> EX
    EX --> STATE[Run-state repository and audit record]
    EX --> OUT[Retry, validated repair PR, or developer escalation]
    OUT --> VERIFY[Observe the follow-up run]
    VERIFY --> STATE
    EV --> AI[AI suggestion adapter for complex cases]
    DEC --> AI
    AI --> ADVICE[Developer-facing advice only]
```

The executor receives actions from the rule engine. The run-state repository prevents two workers from retrying or repairing the same run twice. C1 and C2 cover the live adapters and actions. B8 covers concurrent workers. The [C3 advice component](C3_INCIDENT_ADVICE.md) uses the sanitized event and its escalation decision to produce developer guidance.

## Component view

```mermaid
classDiagram
    class FailureSource {
      +load(repository, runId, jobId) FailureEvent
    }
    class FailureEvent {
      +repository String
      +runId String
      +jobId String
      +kind String
      +stage String
      +attempts int
      +knownFlaky boolean
      +evidence String
    }
    class RuleEngine {
      +evaluate(event) Decision
    }
    class DslParser {
      +parse(policyText) ParseResult
    }
    class Decision {
      +ruleName String
      +action Action
      +reason String
    }
    class Action {
      <<sealed interface>>
    }
    class Retry {
      +delaySeconds int
    }
    class ProposeFix {
      +fixerName String
    }
    class Suggest {
      +message String
    }
    class Escalate {
      +message String
    }
    Action <|.. Retry
    Action <|.. ProposeFix
    Action <|.. Suggest
    Action <|.. Escalate
    class DslRuleEngine
    class RuleSet
    class ParseResult
    class FailureEventQueue {
      +offer(event) boolean
      +poll(timeout, unit) FailureEvent
    }
    class ActionHandler {
      +handle(event, decision) ActionOutcome
    }
    class IncidentWorkerPool {
      +start() void
      +stopAndAwait(timeout, unit) boolean
    }
    class GitHubActionsFailureSource
    class SavedLogFailureSource
    class GuardedActionExecutor
    class ActionExecutor {
      +execute(event, decision) ActionOutcome
    }
    class RunStateRepository {
      +claim(RunKey, actionKey) boolean
      +record(outcome) void
    }
    class WorkflowGraph {
      +findRootCause(jobId) Diagnosis
    }
    FailureSource --> FailureEvent
    DslParser --> ParseResult
    ParseResult --> RuleSet
    DslRuleEngine ..> RuleSet
    RuleEngine <|.. DslRuleEngine
    FailureSource <|.. GitHubActionsFailureSource
    FailureSource <|.. SavedLogFailureSource
    ActionExecutor <|.. GuardedActionExecutor
    IncidentWorkerPool --> FailureEventQueue
    FailureEventQueue --> FailureEvent
    IncidentWorkerPool --> RuleEngine
    IncidentWorkerPool --> RunStateRepository
    IncidentWorkerPool --> ActionHandler
    ShipSafe ..> GuardedActionExecutor
    RuleEngine --> FailureEvent
    RuleEngine --> Decision
    Decision --> Action
    ActionExecutor --> Decision
    GuardedActionExecutor --> RunStateRepository
    ShipSafe --> WorkflowGraph
    ShipSafe --> IncidentWorkerPool
```

The diagram reflects the implemented parser, rule collection, evaluator, source adapters, queue, worker pool, guarded action executor and separate recursive diagnosis graph. The [thread safety argument](THREAD_SAFETY.md) describes synchronization and message passing. The [B7 implementation](B7_ROOT_CAUSE_PLAN.md) returns candidate failures, dependency paths and uncertainty.

## Implemented B2 contracts

| Contract | Producer and consumer | Meaning and boundary |
| --- | --- | --- |
| `FailureSource.load(repository, runId, jobId)` | Aryan's GitHub/fixture adapters produce `FailureEvent`; Hanzila's policy engine consumes it. | Input adapter normalizes logs, masks secrets, and supplies a valid event. Loading does not decide or act. |
| `FailureEvent` | Shared immutable handoff value. | Carries the four exact Assignment 2 fields plus repository/run/job identifiers and sanitized evidence. Unknown `kind` is allowed so the engine can escalate. Negative attempts and missing required fields are rejected. Telemetry ingestion sanitizes and bounds evidence. |
| `RuleEngine.evaluate(event)` | Hanzila implements; Aryan can call it without parsing DSL text. | Select highest matching priority, then file order. Returns `DEFAULT` escalation when no rule matches. No network, retry, or PR side effects. |
| `Decision` and `Action` | Engine produces; executor consumes. | A decision names the matched rule and reason. Typed actions are `Retry`, `ProposeFix`, `Suggest`, and `Escalate`, matching Assignment 2. Constructing one does not execute it. |

Public Java APIs have Javadoc parameters, return/exception behavior where applicable, and explicit preconditions/postconditions. Constructors reject basic invalid values. For the current policy engine and integration status, see the [project checklist](../PROJECT_CHECKLIST.md).

## Decisions to keep the two work lanes independent

1. The GitHub adapter owns log access and failure normalization. The policy engine receives structured data, never GitHub client objects or raw API responses.
2. The parser owns DSL syntax and AST construction. The engine evaluates the AST and returns a value; it never calls the GitHub API.
3. The executor alone performs a retry or validated repair PR. It checks the action allowlist and run state again before acting. A suggestion or escalation is developer-facing text, not a code change.
4. A failed or unrecognized input must finish in a controlled escalation with evidence. Retry exhaustion also escalates.
5. `runId` and `jobId` can be synthetic strings for fixtures, so both teammates can test independently of live GitHub credentials.
6. Aryan reviews any change to these shared contracts before the two lanes rely on them. Hanzila reviews operations changes that interpret them.

## Test partitions written before the business logic

| Area | Normal partition | Boundary or invalid partition | Intended evidence |
| --- | --- | --- | --- |
| Event handoff | Known failure, valid stage, attempts 0 | Unknown kind, blank identity, negative attempts, unsanitized/large evidence | B2 contract test for first three; B3 tests for masking and bounds |
| DSL parsing | Ten submitted valid rules | Missing `;`, wrong field type, unknown action, duplicate name, malformed string | B5 parser tests with line/column diagnostic |
| Rule choice | One match; higher priority wins | Equal-priority file order; no match; retry at limit | B6 tests against all fifteen Assignment 2 fixtures |
| Recursive root cause | One failed job; upstream chain | Branch, missing job, cycle | B7 termination and result tests |
| Concurrent runs | Distinct runs processed together | Two events for same run/action; interleaved state updates | B8 race and duplicate-action tests |
| External action | Eligible retry; allowlisted fixer | Exhausted retry, unknown fixer, failed validation, API error | C2 fake-GitHub and recorded-run tests |
| AI advice | Sanitized complex failure produces a suggestion | Uncertain or unsafe output; provider unavailable | C3 fake-provider test; no model output may execute an action |

`ContractFlowTest` is the first executable test. It uses a fake source and a fake engine to prove that the handoff works without GitHub or ANTLR, and it checks basic invalid values. It does **not** claim the real DSL engine works yet.

## Review gate

The B2 review gate closed when PR #2 merged. The diagrams, four DSL fields, four actions, fake-flow test, and shared handoff contracts are the agreed baseline for parallel implementation. Changes to these shared contracts still need review by both teammates.
