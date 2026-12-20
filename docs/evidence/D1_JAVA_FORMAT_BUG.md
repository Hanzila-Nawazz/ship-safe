# D1 bug report: Java repair semantics and target compatibility

Baseline commit: `df6a7ed`. The initial reproduction used `f86e5a7`, its merge commit with an identical tree (verified by an empty `git diff --stat df6a7ed HEAD`).

## Impact and failing input

Import-like lines in a text block and a block comment were sorted. The text block test compiles both versions and compares the returned string. Java 21 library methods also passed validation despite the Java 17 build target.

## Reproduce and localize

Copy the relevant regression tests and their test-only stubs onto the baseline. The original grouped tests were run before production edits using:

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=*RegressionTest' test
```

The actual failing assertions are reproduced below from [baseline-regressions.txt](runs/baseline-regressions.txt) and, for credential-specific checks, [baseline-credentials.txt](runs/baseline-credentials.txt). Original class names and line numbers identify the pre-fix tests.

```text
[ERROR]   RepairRegressionTest.formattingPreservesTextBlockContents:34 A formatting change must preserve the text block's runtime value ==> expected: <import z.Z;
import a.A;
> but was: <import a.A;
import z.Z;
>
[ERROR]   RepairRegressionTest.preservesImportsInsideBlockComments:62 expected: </*
import z.Z;
import a.A;
*/
import java.io.IOException;
import java.util.List;
class Sample {}
> but was: </*
import a.A;
import z.Z;
*/
import java.io.IOException;
import java.util.List;
class Sample {}
>
[ERROR]   RepairRegressionTest.validatorEnforcesProjectJava17Target:55 expected: <false> but was: <true>
```

JavaFormatFixer treated every line beginning with import as a statement. JavacFixValidator compiled against the running JDK instead of the project release.

## Fix and verification

Recognize import lines only in the lexical package/import header, skipping full comment tokens and stopping at the first other token. Pass --release 17 and disable annotation processing when validating source.

Regression tests: [RepairRegressionTest](../../src/test/java/edu/nust/seecs/shipsafe/execution/RepairRegressionTest.java).

```bash
sh ./mvnw -B -DargLine=-ea '-Dtest=RepairRegressionTest' test
```

The focused regression tests pass with assertions enabled.
