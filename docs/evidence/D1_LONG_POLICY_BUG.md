# D1 bug report: Long conjunction evaluation

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

A legal policy with 10,001 comparisons caused StackOverflowError during evaluation.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   DiagnosisPolicyRegressionTest.longValidAndChainDoesNotOverflowEvaluatorStack:36 Unexpected exception thrown: java.lang.StackOverflowError
```

DslRuleEngine recursively walked the left-deep And tree and PolicyRule used recursion to locate a retry bound.

## Fix and verification

Evaluate conjunctions with an explicit deque in left-to-right short-circuit order. Use the same iterative traversal approach for retry-bound discovery.

Regression tests: [LongPolicyRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/policy/LongPolicyRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=LongPolicyRegressionTest' test
```

The focused regression tests pass with assertions enabled.
