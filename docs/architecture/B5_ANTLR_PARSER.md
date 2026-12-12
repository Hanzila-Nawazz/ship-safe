# B5 ANTLR Parser and Rule AST

## Scope and status

Hanzila's B5 parser is implemented on `feature/policy-antlr-parser` and awaits milestone review. This branch was created from the B4 policy branch while its PR was open, so it includes B4 until that PR merges. The ten submitted rules now live at `src/policy/deployment_rules.dsl`; their content was not edited.

The former `src/assignment2/` directory was renamed to `src/policy/` so its name describes its continuing role. The examples are now `policy_examples.tsv`, and the standalone checker is `PolicyExamplesVerifier.java`. Git blob hashes confirm the DSL and example data are unchanged; the checker still passes all fifteen examples. Historical Assignment 2 documentation remains under `docs/assignment2/` as submission context.

The parser is a real policy input component for the final ShipSafe tool. It does not decide whether a GitHub failure matches a rule or perform a retry/repair; B6 evaluates rules, and C1/C2 connect the decision path to live GitHub Actions and controlled actions. Saved fixtures make tests repeatable; the final integration must also read an actual repository's failed run.

## How it works

`src/main/antlr4/edu/nust/seecs/shipsafe/policy/antlr/ShipSafeRules.g4` defines the accepted A1 syntax: named rules, non-negative priorities, text/boolean/integer comparisons, `and`, and the four typed actions. Comments and whitespace are accepted. Its folder matches the generated Java package. The Maven ANTLR plugin generates a parser during the build; generated files stay in `target/`.

`DslParser.parse(String)` uses ANTLR plus custom visitors to build `PolicyRule` values and one B4 `RuleSet` in source-file order. The condition values form the typed AST. `AttemptsEquals` completes the A1 contract for `attempts == number`; the submitted ten rules use `attempts < number` for bounded retries.

The parser rejects malformed syntax, type/operator mismatches, duplicate names, integer overflow, zero retry delays, retries without an `attempts < limit` condition, and fixer names other than `java_format`. It returns `ParseResult` with either a complete rule collection or line/column `ParseDiagnostic` values. It never returns a partial policy or executes an action. End-of-file errors point to the end of the final content line when trailing whitespace follows the mistake.

## Verification and next handoff

Run from the repository root:

```powershell
.\mvnw.cmd -DargLine=-ea clean test
```

The B5 branch passed 15 tests: six parser tests and nine earlier tests. The parser tests load all ten original rules, inspect names/order and representative condition/action values, accept documented integer equality, and cover malformed and unsafe inputs. The original Assignment 2 checker still reports `PASS: 10 valid rules; 15 matching examples.`

At B6, the engine will evaluate this AST against `FailureEvent`, choose the highest-priority matching rule with file-order ties, and return a `Decision` or safe default escalation. The parser itself has no GitHub credentials or network behavior.
