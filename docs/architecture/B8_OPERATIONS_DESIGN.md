# Telemetry, Run State, Concurrency, and Bounded Execution Design

This note documents Aryan's telemetry and operations lane (`B3`, `B4` run state, `B8`, `C1`, `C2`, and `D1`).

## 1. B3 — Immutable Telemetry and Secret Masking

- `EvidenceSanitizer` strips control characters, masks GitHub tokens (`ghp_...`, `github_pat_...`), `Bearer` tokens, basic-auth URL credentials, and key-value secrets (`TOKEN=`, `API_KEY:`, `PASSWORD=`, etc.), and bounds text to `2000` characters.
- `LogExcerpt` is an immutable value object bounded to `100` lines and `2000` total characters. It defensively copies its input list and exposes an unmodifiable `List<String>`.
- `TelemetryNormalizer` validates non-blank repository/run/job identities, normalizes `kind` and `stage` to lowercase tokens (`"unknown"` when blank), rejects negative `attempts`, and constructs immutable `FailureEvent` records.

## 2. B4 — Run-State Repository ADT

- `RunStateRepository` tracks per-run lifecycle state (`RunStatus`), claimed action keys, and chronological `ActionOutcome` audit records.
- **Abstraction Function (AF):** `states` maps each `RunKey(repository, runId)` to its current `RunStatus`, the set of claimed action keys, and the ordered list of recorded `ActionOutcome` values.
- **Representation Invariant (RI):** `states` is non-null with no null keys or values; every entry key matches `entry.runKey`; `claimedActionKeys` contains no null or blank strings; `outcomes` contains no nulls and every outcome's `runKey()` matches the entry; when `outcomes` is non-empty, `entry.status` equals the last outcome's status.
- `assert checkRep()` runs on entry and exit of every public method. All returned snapshots (`RunState`, `snapshotAll()`) use `Set.copyOf`, `List.copyOf`, and `Map.copyOf` so callers cannot mutate internal collections.

## 3. B8 — Concurrent Workers and Shared-State Protection

- `FailureEventQueue` wraps a bounded `LinkedBlockingQueue<FailureEvent>` for thread-safe producer-consumer handoff.
- `IncidentWorkerPool` runs a fixed pool of worker threads (`shipsafe-worker-*`).
- **Synchronization strategy:**
  1. Queue operations use `LinkedBlockingQueue`'s internal lock.
  2. `RunStateRepository` serializes `markObserved`, `claim`, `record`, `find`, and `snapshotAll` on its monitor lock (`synchronized`).
  3. Because `claim(runKey, actionKey)` is atomic, simultaneous or duplicate events for the same `(repository, runId, actionKey)` return `true` to at most one worker, preventing duplicate retries or duplicate repair PRs.
  4. Worker counters use `AtomicInteger` and `AtomicBoolean`.

## 4. C1 & C2 — GitHub Actions Adapter and Bounded Executor

- `HttpGitHubActionsClient` (JDK `HttpClient`) queries `/actions/runs/{run_id}/jobs`, `/actions/jobs/{job_id}/logs`, `/actions/runs/{run_id}/rerun-failed-jobs`, and `/actions/runs/{run_id}`.
- `LogClassifier` strips echoed `Run ...` / `shell:` script headers before classifying runner output so echoed shell commands alone do not trigger false positives.
- `GuardedActionExecutor` enforces:
  - retry attempt limits (`DEFAULT_MAX_RETRIES = 2`),
  - explicit `AllowlistedFixer` registry (`JavaFormatFixer` for `java_format`),
  - `FixValidator` gate before opening any PR,
  - dedicated `shipsafe/fix-...` repair branches (never pushing straight to `main` or auto-merging), and
  - follow-up verification (`verifyFollowUp`) transitioning successful runs to `RESOLVED` and failures to `ESCALATED`.
