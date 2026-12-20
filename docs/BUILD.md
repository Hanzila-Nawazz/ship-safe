# Build and handoff guide

Install JDK 17 or newer and Git. The Maven Wrapper downloads Maven and dependencies on the first build. Run all commands from the repository root.

Linux/macOS:

```bash
sh ./mvnw -B -DargLine=-ea clean verify
java -ea -jar target/ship-safe.jar --demo
```

Windows PowerShell:

```powershell
.\mvnw.cmd -B -DargLine=-ea clean verify
java -ea -jar target/ship-safe.jar --demo
```

The default Maven build generates the ANTLR parser, compiles Java 17 sources, runs assertion-enabled JUnit tests, and packages the application with its runtime dependencies and main-class manifest in `target/ship-safe.jar`.

## Current verification

The final suite contains **119 tests**, including two optional model smoke tests. All five new regressions pass. The clean verification passed with no failures. See the [verification output](evidence/runs/verify.txt). See [CLI output](evidence/runs/cli.txt) for the runnable jar demonstrations.

Check public Javadocs after the build:

```bash
javadoc -quiet -Xdoclint:all -tag 'implNote:a:Implementation Note:' -classpath target/ship-safe.jar -d target/javadoc $(find src/main/java -name '*.java')
```

## Folder guide

| Path | Why it exists |
| --- | --- |
| `pom.xml` | Build configuration: Java 17, dependency versions, resource copying, and test plugins. |
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Same Maven version and build command for both teammates. |
| `src/main/java/edu/nust/seecs/shipsafe/` | Application source. Contains the CLI, parser, telemetry, concurrency, executor and diagnosis code. |
| `src/test/java/edu/nust/seecs/shipsafe/` | JUnit tests. Includes packaged policy, contract, regression and integration tests. |
| `src/policy/` | The ten deployment rules, examples, and standalone checker; these remain the policy baseline. |
| `docs/` | Course handouts, decisions, build instructions, team ownership, and milestone status. |

ANTLR's **runtime dependency** was added in B1. B5 adds the pinned ANTLR code-generation plugin and `.g4` grammar; Maven now generates parser sources under ignored `target/` during a build. The B1 build remained small until parsing was implemented.

The B5 grammar lives under `src/main/antlr4/edu/nust/seecs/shipsafe/policy/antlr/`, matching the package of its generated Java files under `target/generated-sources/antlr4/`. If VS Code keeps stale red Java diagnostics after a successful `clean test`, open the repository root containing `pom.xml` and run **Java: Import Java projects in workspace**. If the old diagnostics remain, run **Java: Clean Java Language Server Workspace** and let it reload. Use the Java extension's standard mode so Maven dependencies and generated sources are resolved. Generated files in `target/` should not be edited directly.

## B1 review gate

Both teammates ran the documented build. Aryan verified a fresh Windows/JDK 17 clone and reviewed PR #1. Hanzila merged it. B2's shared contracts merged through PR #2.
