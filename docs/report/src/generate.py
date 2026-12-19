"""Generate the ShipSafe report from repository evidence and Graphviz sources."""
import datetime
from pathlib import Path
import subprocess
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Mm, Pt, RGBColor

SRC = Path(__file__).resolve().parent
ROOT = SRC.parents[2]
OUT = SRC.parent
for source in sorted(SRC.glob("*.dot")):
    subprocess.run(["dot", "-Tpng", "-Gdpi=180", str(source), "-o",
                    str(source.with_suffix(".png"))], check=True)

doc = Document()
sec = doc.sections[0]
sec.page_width, sec.page_height = Mm(210), Mm(297)
sec.top_margin, sec.bottom_margin = Mm(17), Mm(17)
sec.left_margin, sec.right_margin = Mm(17), Mm(17)
sec.header_distance, sec.footer_distance = Mm(8), Mm(8)
styles = doc.styles
for name in ["Normal", "Body Text"]:
    style = styles[name]
    style.font.name = "Liberation Sans"
    style.font.size = Pt(11)
    style.paragraph_format.space_after = Pt(7)
    style.paragraph_format.line_spacing = 1.12
for name, size in [("Title", 38), ("Heading 1", 23), ("Heading 2", 15)]:
    style = styles[name]
    style.font.name = "Liberation Sans"
    style.font.size = Pt(size)
    style.font.color.rgb = RGBColor.from_string("173C60")
    style.paragraph_format.space_after = Pt(8)
styles["Heading 2"].paragraph_format.space_before = Pt(9)
footer = sec.footer.paragraphs[0]
footer.alignment = WD_ALIGN_PARAGRAPH.RIGHT
footer.add_run("ShipSafe  |  SE-314  |  ")
field = OxmlElement("w:fldSimple")
field.set(qn("w:instr"), "PAGE")
footer._p.append(field)
header = sec.header.paragraphs[0]
header.add_run("SHIPSAFE   /   SOFTWARE CONSTRUCTION").font.size = Pt(9)

def para(text):
    doc.add_paragraph(text)

def section(title, text):
    doc.add_heading(title, 2)
    para(text)

def page(title):
    doc.add_page_break()
    doc.add_heading(title, 1)

def code(text):
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(8)
    p.paragraph_format.line_spacing = 1.05
    run = p.add_run(text)
    run.font.name = "Liberation Mono"
    run.font.size = Pt(9)
    shade = OxmlElement("w:shd")
    shade.set(qn("w:fill"), "F0F4F7")
    p._p.get_or_add_pPr().append(shade)

def table(headers, rows, widths=None):
    t = doc.add_table(rows=1, cols=len(headers))
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.style = "Table Grid"
    t.autofit = False
    if widths:
        for col, width in zip(t.columns, widths):
            col.width = Inches(width)
    for index, values in enumerate([headers] + rows):
        cells = t.rows[0].cells if index == 0 else t.add_row().cells
        for j, (cell, text) in enumerate(zip(cells, values)):
            if widths:
                cell.width = Inches(widths[j])
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            p = cell.paragraphs[0]
            p.paragraph_format.space_after = Pt(4)
            p.paragraph_format.space_before = Pt(4)
            p.paragraph_format.line_spacing = 1.05
            r = p.add_run(text)
            r.font.size = Pt(10)
            if index == 0:
                r.bold = True
                r.font.color.rgb = RGBColor(255, 255, 255)
                shade = OxmlElement("w:shd")
                shade.set(qn("w:fill"), "173C60")
                cell._tc.get_or_add_tcPr().append(shade)
        trpr = t.rows[index]._tr.get_or_add_trPr()
        trpr.append(OxmlElement("w:cantSplit"))
    t.rows[0]._tr.get_or_add_trPr().append(OxmlElement("w:tblHeader"))

def picture(name, caption, width=6.7):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.add_run().add_picture(str(SRC / (name + ".png")), width=Inches(width))
    p = doc.add_paragraph(caption)
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].italic = True
    p.runs[0].font.size = Pt(10)

# 1
doc.add_paragraph().paragraph_format.space_after = Pt(90)
doc.add_heading("ShipSafe", 0)
doc.add_heading("Secure Deployment Incident Agent", 2)
para("Semester Project Report")
para("SE-314 Software Construction AB")
para("Class 2K24-BESE-15")
doc.add_paragraph().paragraph_format.space_after = Pt(30)
doc.add_heading("Team members", 2)
para("Hanzila Nawaz\nCMS ID: ________")
para("Aryan\nCMS ID: ________")
doc.add_paragraph().paragraph_format.space_after = Pt(35)
para("SEECS, NUST\nDefense & Security domain")

# 2
page("Contents")
table(["Section", "Page"], [
    ("Problem and domain", "3"), ("Architecture and UML class model", "4"),
    ("Component and data flow", "5"), ("Phase 1: Defensive contracts and immutability", "6"),
    ("Phase 1: Equivalence partitions and test-first", "7"),
    ("Phase 1: Recursive search and termination", "8"),
    ("Phase 2: ADTs and representation exposure", "9"),
    ("Phase 2: Grammar, AST and error recovery", "10"),
    ("Bug-fix sprint: diagnosis depth", "11"),
    ("Bug-fix sprint: duplicate action", "12"),
    ("Phase 3: Concurrency and race prevention", "13"),
    ("Phase 3: DSL execution and integration", "14"),
    ("Phase 3: Git workflow and teamwork", "15"),
    ("Build, tests and CLI evidence", "16"),
    ("Limitations and rubric mapping", "17")], [5.8,.8])
para("The CEP topic mapping follows the three phases in the course handout. The evidence paths in this report are relative to the project root. The original requirements are in docs/course/Semester Project CEP (2).docx.")

# 3
page("Problem and domain")
section("Defense & Security", "ShipSafe protects the software release pipeline. A build or deployment may fail due to a missing secret, a security advisory, an ordinary test failure or a transient network problem. These incidents need different responses. Repeating a failed job without a limit can waste time and hide a real problem. Automatically editing arbitrary source files can introduce new defects.")
section("Project objective", "The agent ingests contextual telemetry from GitHub Actions or saved runner logs. It turns the evidence into typed data, evaluates a custom policy, and permits only a bounded action. It records an audit outcome and can observe a later workflow. This makes the response explainable to a developer and preserves the review boundary around source changes.")
table(["Input", "Policy response", "Reason"], [
    ("Network timeout or rate limit", "Retry within cap", "A transient fault may clear."),
    ("Explicitly known flaky test", "One prior-retry boundary", "Retry only when explicitly identified."),
    ("Java formatting failure", "Validated repair PR", "The edit is deterministic and reviewable."),
    ("Compilation or ordinary test failure", "Developer suggestion", "A semantic fix requires judgment."),
    ("Missing secret, security, permissions, health or unknown", "Escalation", "Sensitive or uncertain recovery requires a developer.")], [2.35,2,2.25])
section("Scope", "The checklist frames the domain as Defense & Security through protection of software release pipelines. The CLI offers live read-only ingestion and repeatable simulated actions. Local or hosted model advice is optional and can explain an escalation using sanitized evidence. The policy and executor retain control over actions.")
para("Evidence: docs/PROJECT_CHECKLIST.md, src/policy/deployment_rules.dsl and the saved GitHub runner excerpts under src/test/resources/github-actions/demo-failures/.")

# 4
page("Architecture and UML")
para("Phase 1 concept: UML shows responsibilities, interfaces and relationships before the components depend on each other. The main contracts are FailureSource, RuleEngine and ActionExecutor. The records provide shared data types across these boundaries.")
picture("class", "Figure 1. Core entities, agent structure and Action hierarchy.")
section("Design choice", "A sealed Action interface limits the possible action types. The rule engine returns a Decision record, and GuardedActionExecutor handles its action. This enables separate tests for policy decisions and effects. ContractFlowTest.sourceAndEngineCanWorkTogetherBeforeGithubAndAntlrExist uses test doubles through the shared interfaces.")
para("Code: core/FailureEvent.java, core/Decision.java, core/Action.java, concurrency/IncidentWorkerPool.java, execution/GuardedActionExecutor.java and policy/RuleSet.java.")

# 5
page("Component and data flow")
picture("components", "Figure 2. Input, policy data, concurrent decisions, actions and audit flow.")
section("Architectural specifications", "GitHubActionsFailureSource.load selects a failed job and LogClassifier.classify produces the normalized kind and stage. The policy is loaded independently through DslParser.parse. Workers receive immutable events from the queue, claim the selected action and use the execution boundary. WorkflowGraph.findRootCause provides a separate bounded diagnosis operation. IncidentAdviser.advise may attach text recommendations to escalations.")
para("The separation lets us change input adapters, DSL contents or the execution gateway while keeping event and decision contracts stable. OperationsEndToEndTest.endToEndSavedLogsThroughDslEngineToBoundedExecutionAndFollowUp exercises the integrated path using saved inputs and controlled writes.")

# 6
page("Phase 1: Contracts and immutability")
section("Defensive contracts", "A precondition describes valid input. A postcondition describes the guarantee after a call. Public methods document parameters, returns, exceptions and conditions in Javadoc. The FailureEvent constructor rejects invalid identities and negative attempts. DslRuleEngine.evaluate requires a valid event and returns one policy decision. GuardedActionExecutor.execute validates its event and decision before trying to claim the action. Invalid data fails at the boundary, before an external effect.")
section("Immutable telemetry", "FailureEvent, Decision and Action records hold immutable values. LogExcerpt copies and sanitizes lines, counts line breaks within its character budget and exposes an unmodifiable list. WorkflowGraph copies prerequisite lists and returns immutable candidate paths and diagnostics. These snapshots can be handed to workers safely.")
table(["Code / method", "Guarantee and test"], [
    ("FailureEvent constructor", "Valid identity and attempts. ContractFlowTest.invalidContractValuesFailAtConstruction."),
    ("LogExcerpt constructor / lines()", "100 lines and 2,000 characters maximum. TelemetryImmutabilityTest.defensiveCopiesPreventExternalMutationOfLogExcerpt."),
    ("EvidenceSanitizer.sanitize()", "Masks known credential patterns. TelemetryRegressionTest.masksJsonCredentials and masksPemBody."),
    ("WorkflowGraph.Job constructor", "Copies and sorts prerequisites. WorkflowGraphTest.ownsItsInputsAndReturnsImmutableEvidence.")], [2.45,4.15])
para("Why: defensive copying removes aliasing between producers and consumers. Bounds reduce the chance of unbounded log storage. Sanitization at entry and audit boundaries reduces credential exposure. Assertions check internal assumptions during testing, while public argument validation remains active in normal execution.")

# 7
page("Phase 1: Partition testing")
para("Equivalence partitioning groups inputs that should behave alike. Boundary analysis checks values next to a limit. Black-box tests use public behavior and white-box tests inspect the representation. The B2 contract tests and documented partitions came before the business logic. The 15 Assignment 2 examples remain executable policy cases.")
table(["Partition", "Example", "Expected result"], [
    ("Recognized transient", "network_timeout, attempts 0", "Retry 30 seconds"),
    ("Known flaky / ordinary", "knownFlaky true / false", "Bounded retry / developer suggestion"),
    ("Unknown / unsafe", "missing_secret or unclassified", "Escalation"),
    ("Valid / invalid syntax", "valid rule / malformed name", "RuleSet / diagnostics"),
    ("Graph completeness", "success, missing, unknown, cycle", "Stop or report issue"),
    ("Repeated / distinct runs", "same key / different keys", "One claim / independent processing")], [2.0,2.35,2.25])
doc.add_heading("Boundary values", 2)
table(["Boundary", "Cases", "Expected"], [
    ("Retry cap 2", "attempts 1, 2, 3", "Retry, escalate, escalate"),
    ("Flaky cap 1", "attempts 0, 1", "Retry, escalate"),
    ("Graph depth", "128, 129 jobs", "Within limit, depth issue"),
    ("Severity count", "0, 10", "Unknown, dependency vulnerability"),
    ("Stream count", "0, 1, nonnumeric", "Usage, one decision, usage"),
    ("Evidence length", "2,000 and oversized", "Bounded, truncated")], [2.0,2.35,2.25])
para("Tests: DslRuleEngineTest.enforcesRetryBoundaryAndPreservesTheConfiguredDelay, WorkflowGraphTest.boundsRecursionAndDoesNotInventAJobBeyondTheLimit, ClassificationRegressionTest.zeroSeverityCountsAreIgnoredWithoutRemovingEvidence, CliRegressionTest and TelemetryRegressionTest. The test-first process reproduces defects with a failing assertion before changing implementation.")

# 8
page("Phase 1: Recursive search")
section("Concept and algorithm", "A recursive search follows a job's prerequisites to find failed jobs without observed upstream failures. The active path records ancestry and explains candidates. WorkflowGraph.findRootCause returns sorted candidates and issues. Search.trace visits failed and skipped jobs, records missing, unknown, cycle and depth issues, and caches each expanded job and remaining depth.")
section("Why two searches?", "A cycle can make a DFS return early before reaching a failure through a different branch. Search.reachesFailure evaluates bounded reachability independently of the active path. Its result depends only on job and remaining budget. A walk reaching a failed job has a simple path no longer than that walk. This prevents a cycle-cut result from falsely naming a downstream failure as the cause.")
section("Termination and complexity", "Both recursive searches stop at missing, unknown or successful jobs and zero remaining depth. Trace also stops at active ancestors and cached states. Reachability stops at a failed job or cached state. Each recursive edge decreases the remaining depth by one from 128, so no recursion can continue indefinitely. For V jobs, E dependencies and depth limit D, the two caches hold O(DV) entries. State expansion takes O(D(V+E)) work, cycle-path marking at most O(D²E), and candidate copying and sorting O(DV + V log V). One representative traversal is expanded per state.")
code("Root causes for deploy:\nCandidate[jobId=compile, path=[deploy, package, compile]]\nComplete: true")
para("Actual output from --diagnose. Tests: WorkflowGraphTest.revisitsSharedPrerequisiteAfterLongerPathHitsTheDepthLimit and DiagnosisRegressionTest.cycleMemoizationDoesNotInventDownstreamRootCause. The 60-layer cyclic graph regression uses assertTimeoutPreemptively with a two-second limit. It reports a cycle and no root candidate.")
para("Design evidence: docs/architecture/B7_ROOT_CAUSE_PLAN.md and docs/evidence/D1_DIAGNOSIS_CYCLE_BUG.md.")

# 9
page("Phase 2: ADTs and rep exposure")
para("An abstract data type defines what its operations mean and hides its storage. The abstraction function (AF) maps the representation to the domain value. The representation invariant (RI) defines valid internal states. A private checkRep() is called through assertions in applicable public methods.")
table(["ADT", "AF", "RI and enforcement"], [
    ("RuleSet", "Ordered list of named policy rules.", "Nonempty immutable list, no nulls or duplicate names. Constructor and public operations assert checkRep()."),
    ("RunStateRepository", "Map from RunKey to lifecycle, claimed action keys and ordered audit history.", "Matching keys, valid statuses and outcomes, nonblank claims, current status equals last outcome. Synchronized operations assert checkRep()."),
    ("WorkflowGraph", "Map from job IDs to immutable job snapshots and prerequisite links.", "Unique IDs match map keys. Immutable lists and map. Missing references are allowed to diagnose incomplete input."),
    ("LogExcerpt", "Bounded sanitized log lines with source and truncation flag.", "Lines are non-null, bounded and cannot include embedded line breaks.")], [1.55,2.25,2.8])
section("Prevention of representation exposure", "RuleSet owns the supplied list, and rules() returns an immutable list. RunStateRepository.find and snapshotAll return immutable snapshots. Internal sets and lists never leave the repository. RuleSetTest.privateRepresentationIsFinalAndUnmodifiable inspects fields, RuleSetTest.ownsItsCollectionAndExposesNoMutableList attempts mutation, and RunStateRepositoryTest.snapshotsExposeNoInternalRepresentation verifies returned data.")
para("Why: invariants make correctness local to each ADT. The monitor protects repository checks from concurrent modification. Immutable values preserve the state seen by a caller after a later worker update.")

# 10
page("Phase 2: Grammar and AST")
para("ANTLR generates the lexer and parser from ShipSafeRules.g4. The grammar accepts one or more named rules, priority, an AND chain of typed comparisons and one action. A visitor in DslParser builds typed Condition and Action nodes and then a RuleSet.")
code('policy: ruleDecl+ EOF;\nruleDecl: RULE NAME PRIORITY INT WHEN condition THEN action SEMI;\ncondition: comparison (AND comparison)*;\ncomparison: (KIND | STAGE) EQ STRING\n          | ATTEMPTS (EQ | LT) INT\n          | KNOWN_FLAKY EQ (TRUE | FALSE);\naction: RETRY LPAREN INT RPAREN\n      | PROPOSE_FIX LPAREN STRING RPAREN\n      | SUGGEST LPAREN STRING RPAREN\n      | ESCALATE LPAREN STRING RPAREN;')
section("AST and error recovery", "The visitor converts parse-tree alternatives into records such as TextEquals, AttemptsLessThan, BooleanEquals and And. The parser collects lexer/parser diagnostics with line and column, rejects invalid semantic values and returns ParseResult. The caller can correct the text and parse again. An invalid policy never reaches rule execution. This design gives typed evaluation and avoids hand-written string matching for policy syntax.")
code("rule broken\n$ java -ea -jar target/ship-safe.jar --policy target/invalid.dsl\n1:6: mismatched input 'broken' expecting NAME\nExit code: 2\n\n$ java -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl\nParsed 10 policy rules:")
para("The output is excerpted from docs/evidence/runs/cli.txt. DslParserTest.returnsLineAndColumnForMalformedSyntaxAndKeepsRunning verifies recovery with a corrected rule. Other tests reject duplicate names, unknown fixers, unsafe retries, overflowing integers and unterminated strings. LongPolicyRegressionTest checks a long valid AND chain.")

# 11
page("Bug-fix sprint: diagnosis depth")
table(["Bug and baseline evidence", "Fix and regression"], [
    ("Depth lost a valid shorter path (PR #8)", "Cache by remaining depth. WorkflowGraphTest."),
    ("Duplicate claim (PR #15)", "Worker claim context. GuardedActionExecutorTest."),
    ("Cycle-dependent cache / exponential paths", "Bounded traversal and independent reachability. DiagnosisRegressionTest."),
    ("Stale retry and global follow-up lock", "Live attempt and per-run lock. ExecutionRegressionTest."),
    ("Zero-severity false match", "Count-aware matching. ClassificationRegressionTest."),
    ("CLI usage and stream output", "Parsed bootstrap, worker output and ordered summary. CliRegressionTest."),
    ("Masking, format, adapter, policy and advice failures", "Targeted regressions documented in docs/evidence/.")], [2.9,3.7])
section("Bug 1: Reproduction and localization", "Baseline 3600a36. The graph contains deploy -> chain-0 -> ... -> chain-125 -> shared -> build and a shorter deploy -> shared -> build path. The long path hits the 128-job limit first. It cached false by job ID, so the short route skipped shared and lost the known failed build.")
code("candidate with shared prerequisite SKIPPED ==> expected:\n<[Candidate[jobId=build, path=[deploy, shared, build]]]>\nbut was: <[]>\nTests run: 1, Failures: 1, Errors: 0, Skipped: 0")
section("Fix and verification", "The final implementation expands a job again when a different depth budget is available. It retains the long branch's depth issue and returns the candidate through the short branch. The regression passes for both skipped and failed shared jobs. This avoids hiding a valid cause or inventing one from incomplete depth evidence.")
para("Evidence: docs/evidence/D1_DIAGNOSIS_DEPTH_BUG.md, PR #8, and WorkflowGraphTest.revisitsSharedPrerequisiteAfterLongerPathHitsTheDepthLimit.")

# 12
page("Bug-fix sprint: duplicate claim")
section("Bug 2: Reproduction", "Baseline 681cb66. IncidentWorkerPool.processSingle claimed the action before invoking the guarded executor. GuardedActionExecutor.execute attempted the same claim again. Its first real retry was therefore suppressed as a duplicate and escalated.")
code('GuardedActionExecutorTest.workerPoolWithGuardedExecutorDoesNotSuppressFirstClaimedAction\nFirst claimed retry must execute once instead of being suppressed\n==> expected: <1> but was: <0>\nTests run: 1, Failures: 1, Errors: 0, Skipped: 0')
section("Localization and fix", "The run-state claim operation was correct. The error was between worker and executor boundaries. A ThreadLocal records the precise run and action key for the worker's active claim. The executor checks holdsActiveClaim before trying to claim again. The worker clears the context in finally. Standalone execution still claims through the repository. A duplicate returns a suppressed outcome without overwriting the original run state.")
section("Verification", "The regression now observes exactly one rerun and RETRY_REQUESTED. ConcurrentIncidentProcessingTest.suppressesDuplicateSimultaneousEventsForSameRun checks simultaneous events. ExecutionRegressionTest.duplicateDoesNotOverwritePendingRetryStatus checks audit state. Both bug reports preserve the failing assertion and reproduction instructions.")
para("Evidence: docs/evidence/D1_DOUBLE_CLAIM_BUG.md and PR #15.")
section("Additional retry follow-up regression", "A stale attempt-zero event can arrive when the live workflow has attempt two. The next expected attempt is three. The executor now computes the expectation from the live attempt used to check the cap. The old failure remains pending and the new success resolves it. ExecutionRegressionTest.staleEventWaitsForAttemptAfterLiveAttempt reproduced the error before the change.")

# 13
page("Phase 3: Concurrency")
picture("concurrency", "Figure 3. Message passing and shared-memory synchronization.")
section("Thread safety argument", "LinkedBlockingQueue publishes immutable events from producer to consumers with a happens-before relationship. Each dequeue removes one entry. RunStateRepository serializes claims and records on its monitor, so two callers attempting the same key cannot both insert it. AtomicBoolean and AtomicInteger guard worker flags and counts. The worker ThreadLocal belongs to its executing thread and is cleared in finally.")
para("Follow-up metadata and run locks use ConcurrentHashMap. Every verifier of the same run obtains the same lock. Lookup, terminal record and cleanup occur in that critical section, making terminal recording indivisible for competing callers. HTTP and sleeps hold only the individual run lock. Independent runs can poll concurrently. The repository monitor is acquired for short state operations.")
para("Tests: ConcurrentIncidentProcessingTest.mixedConcurrentStressPreservesAtMostOnceActionPerRun, ExecutionRegressionTest.competingFollowUpCallsRecordCompletionOnlyOnce and pendingRunDoesNotBlockAnotherRunDuringSleep. The final stream summary is printed after workers terminate, in ascending run order. Live worker lines can arrive in any order.")

# 14
page("Phase 3: DSL execution and integration")
picture("sequence", "Figure 4. Retry incident sequence (follow-up starts after action processing).")
section("Code as data", "DslRuleEngine.evaluate walks typed conditions and chooses the highest priority matching rule, with file order breaking ties. If nothing qualifies, it escalates by default. Changing a rule changes the action without recompiling Java. OperationsEndToEndTest.changingDslRuleChangesEndToEndDecision demonstrates replacing a retry with escalation. The engine uses local evaluation state and an iterative AND traversal.")
section("External effects and safeguards", "GuardedActionExecutor checks the live retry cap, waits for the configured delay and observes the next attempt. JavaFormatFixer prepares only allowlisted deterministic header import and whitespace edits. JavacFixValidator validates against Java 17 before the repair gateway opens a review branch PR. Repair follow-up associates a merged commit with the new workflow. Optional IncidentAdviser.advise preserves the escalation and checks a quoted excerpt. The gateway and model provider interfaces permit controlled test doubles.")
para("Why: policy changes are reviewable as text, and source changes require validation and developer review. Tests include GuardedActionExecutorTest, RepairFollowUpTest, AdviserRegressionTest and OperationsEndToEndTest.")

# 15
page("Phase 3: Git workflow and teamwork")
para("Feature branches separated policy work from telemetry and operations. Hanzila owned the policy lane and Aryan owned telemetry and operations. The shared B2 interfaces let both lanes proceed. Branches were integrated using PRs and milestone tests. The local history contains merged PRs #1 through #17. Reviews were recorded for the PRs except #2 and #17.")
table(["PR", "Milestone / branch purpose", "Review"], [
    ("1", "Project bootstrap", "Recorded"),
    ("2", "Architecture contracts", "None"),
    ("3–6", "Rule ADT, parser, evaluation, diagnosis", "Recorded"),
    ("7", "Incident advice", "Recorded"),
    ("8", "Diagnosis depth bug", "Recorded"),
    ("9", "Project handoff docs", "Recorded"),
    ("10–12", "Immutable telemetry, run state, workers", "Recorded"),
    ("13–14", "GitHub adapter and bounded actions", "Recorded"),
    ("15", "Duplicate claim bug", "Recorded"),
    ("16", "Operations integration", "Recorded"),
    ("17", "Final demo evidence", "None")], [.8,4.35,1.45])
section("Reason for the workflow", "Focused feature and bugfix branches keep changes reviewable and make a failing behavior traceable to specific commits. A teammate can run the tests against a known branch tip. The branch can then be merged after the review gate. The final demonstration, rehearsal and viva are shared.")
para("Evidence: git log --merges, docs/TEAM_WORK_PLAN.md, docs/handoff/README.md, docs/PROJECT_CHECKLIST.md. Repository: github.com/Hanzila-Nawazz/ship-safe.")

# 16
page("Build, tests and CLI evidence")
para("Install JDK 17 or newer and Git. The Maven Wrapper builds and creates the runnable jar from the repository root.")
code("Linux/macOS\nsh ./mvnw -B -DargLine=-ea clean verify\nWindows PowerShell\n.\\mvnw.cmd -B -DargLine=-ea clean verify\n\njava -ea -jar target/ship-safe.jar\njava -ea -jar target/ship-safe.jar --demo\njava -ea -jar target/ship-safe.jar --policy src/policy/deployment_rules.dsl\njava -ea -jar target/ship-safe.jar --stream 12\njava -ea -jar target/ship-safe.jar --diagnose")
section("Test record", "The final clean verification passed: 119 tests, 0 failures, 0 errors and 2 skipped. The skipped tests are optional model smoke tests. The full output is in docs/evidence/runs/verify.txt. The shaded jar was built and exercised.")
cli = (ROOT / "docs/evidence/runs/cli.txt").read_text()
actual = cli.splitlines()
selected = [next(line for line in actual if line.startswith(prefix)) for prefix in [
    "ShipSafe bootstrap ready:", "ShipSafe offline demo complete:",
    "Root causes for deploy:", "Candidate[jobId=compile", "Complete: true",
    "Stream complete:"]]
code("\n".join(selected))
para("Actual jar outputs. The demo includes two escalations, a resolved retry at attempt two and a validated repair proposal. The stream shows each worker's decision before the ordered summary. The producer uses seed 314 and three workers. The demo's GitHub writes use stand-ins.")
para("Full transcripts: docs/evidence/runs/cli.txt. The original 10 policy rules and 15 expected decisions are under src/policy/. The GitHub read-only command and the recorded demo run IDs are in docs/handoff/DEMO.md.")

# 17
page("Limitations and rubric mapping")
para("GitHub ingestion is read-only through the CLI. A controlled live GitHub write and follow-up remain open. The demo's writes use test gateways. State and claims live in memory, so multiple process instances or restarts require persistent coordination. Log classification uses recognizable patterns and can miss unfamiliar failures. Dependency diagnosis needs job links supplied by the caller and reports incomplete evidence. Repair automation covers one allowlisted formatter. Model advice is optional and may be unavailable or inaccurate. The joint rehearsal and viva are pending.")
table(["CEP criterion", "Weight", "Evidence"], [
    ("Idea and domain selection", "10%", "Assignment 2 context, checklist. Submission timing needs course record."),
    ("Architectural specifications & immutability", "15%", "Figures 1–2, Javadocs, B2, TelemetryImmutabilityTest."),
    ("Testing, assertions & localization", "10%", "Page 7, D1 reports, baseline failures, regressions."),
    ("ADT design & invariants", "15%", "Page 9, RuleSetTest, RunStateRepositoryTest."),
    ("Grammar, ANTLR & AST", "10%", "Grammar source, DslParserTest, real invalid-policy output."),
    ("Concurrency, Git & teamwork", "10%", "Figures 3–4, concurrency tests, THREAD_SAFETY.md, merged PRs."),
    ("Documentation", "10%", "Architecture notes, build guide, report and CEP_EVIDENCE.md."),
    ("Demonstration & presentation", "10%", "DEMO.md, jar transcripts, actual saved logs. Live write, rehearsal and viva pending.")], [2.35,.7,3.55])
para("The course rubric lists the weights above. The evidence map is maintained in docs/handoff/CEP_EVIDENCE.md. The checklist records milestone completion. Source files and test names in this report refer to the same repository tree as the reproduced CLI transcript.")

doc.core_properties.title = "ShipSafe Project Report"
doc.core_properties.author = "Hanzila Nawaz and Aryan"
doc.core_properties.comments = ""
doc.core_properties.created = datetime.datetime(2026, 12, 20)
doc.core_properties.modified = datetime.datetime(2026, 12, 20)
doc.save(OUT / "ShipSafe_Project_Report.docx")
