# B1 Build and Handoff Guide

## What B1 provides

The repository now has a conventional Java/Maven build. It compiles for Java 17, includes the ANTLR runtime for the later parser, and uses JUnit for tests. Maven copies the ten Assignment 2 rules into the built application's `policies/` resources. The current command-line entry point only reports that those rules are available; it does not monitor deployments yet.

The `edu/nust/seecs/shipsafe` folders under `src/main/java` and `src/test/java` map the base Java package `edu.nust.seecs.shipsafe`. Java maps each dot in a package name to a folder; `policy` and future `telemetry` folders are subpackages, not separate projects.

## Requirements and commands

- Install JDK 17 or newer. Check with `java -version`.
- From the repository root, run `.\mvnw.cmd clean test` in Windows PowerShell, or `sh ./mvnw clean test` on macOS/Linux.
- On the first run, the checked-in Maven Wrapper downloads Maven 3.9.15 if it is not cached. Maven then downloads the configured dependencies. Internet access is needed for those first downloads.
- A successful build ends with `BUILD SUCCESS`. The B7 clean build passed 30 tests with assertions enabled. See the [B7 verification command](architecture/B7_ROOT_CAUSE_PLAN.md#verification).
- Run the bootstrap CLI with `java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe`. It should print `ShipSafe bootstrap ready: 10 policy rules available.`
- The original policy checker remains available in `src/policy/`. From that folder, run `java PolicyExamplesVerifier.java`; it should finish with `PASS: 10 valid rules; 15 matching examples.`

The wrapper scripts are based on Apache Maven Wrapper 3.3.4's `only-script` distribution. The Windows script includes a small null-target check so it works when the Maven home folder is an ordinary directory. Maven `target/` output, local cache folders, IDE files, and `.env` secrets are ignored by Git.

## Folder guide

| Path | Why it exists |
| --- | --- |
| `pom.xml` | Build configuration: Java 17, dependency versions, resource copying, and test plugins. |
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Same Maven version and build command for both teammates. |
| `src/main/java/edu/nust/seecs/shipsafe/` | Application source. It currently contains a minimal CLI entry point. |
| `src/test/java/edu/nust/seecs/shipsafe/` | JUnit tests. The first test checks that the submitted rule file is packaged. |
| `src/policy/` | The ten deployment rules, examples, and standalone checker; these remain the policy baseline. |
| `docs/` | Course handouts, decisions, build instructions, team ownership, and milestone status. |

ANTLR's **runtime dependency** was added in B1. B5 adds the pinned ANTLR code-generation plugin and `.g4` grammar; Maven now generates parser sources under ignored `target/` during a build. The B1 build remained small until parsing was implemented.

The B5 grammar lives under `src/main/antlr4/edu/nust/seecs/shipsafe/policy/antlr/`, matching the package of its generated Java files under `target/generated-sources/antlr4/`. If VS Code keeps stale red Java diagnostics after a successful `clean test`, open the repository root containing `pom.xml` and run **Java: Import Java projects in workspace**. If the old diagnostics remain, run **Java: Clean Java Language Server Workspace** and let it reload. Use the Java extension's standard mode so Maven dependencies and generated sources are resolved. Generated files in `target/` should not be edited directly.

## What was verified here

The clean build and test passed with JDK 25 compiling for Java 17: one JUnit test, zero failures. The CLI printed that ten policy rules were available. The Assignment 2 checker still passed ten rules and fifteen examples. Maven dependencies were read from an ignored local workspace cache for this verification; that cache is not project source and must not be committed.

Hanzila confirmed `.\mvnw.cmd clean test` succeeds in his own PowerShell. Aryan then verified commit `008ca55` from a fresh Windows/JDK 17 clone: one passing test, the expected CLI output, and the Assignment 2 checker passing ten rules and fifteen examples. He approved PR #1, which Hanzila merged into `main` on 2026-12-12.

## Exact environment issues and local troubleshooting

1. **Branch creation in this agent session:** `git switch -c feature/project-bootstrap` returned `fatal: cannot lock ref 'refs/heads/feature/project-bootstrap': unable to create directory for .git/refs/heads/feature/project-bootstrap`. The session's filesystem permissions allow reading `.git` but deny the needed write. Hanzila successfully created the branch in his own PowerShell. This was an agent-session permission issue, not a corrupt repository.
2. **Restricted Maven cache in this agent session:** Maven initially tried `C:\.m2\repository`, which this session cannot create. Pointing it to `C:\Users\hn739\.m2\repository` let Maven find cached plugins, but Java compilation could not read some dependency JARs there (`AccessDeniedException`). Copying that cache to an ignored workspace folder allowed a clean build. A normal local terminal should use your writable user cache automatically; these extra steps are only for this restricted agent session.
3. **Network in this agent session:** Maven Central downloads returned `Permission denied: getsockopt`. First-time wrapper or dependency downloads therefore could not be verified here. If your own terminal cannot reach Maven Central, connect to the internet or use your university-approved repository mirror, then rerun `.\mvnw.cmd clean test`.

Earlier offline attempts also exposed incomplete versions in the machine's existing Maven cache: the ANTLR generator plugin was unavailable, Surefire 3.5.4 lacked some dependencies, JUnit 5.11.4 lacked its launcher, and the default Maven Clean plugin lacked a shared utility. B1 now uses ANTLR **runtime** 4.13.2, JUnit 6.0.3, Surefire 3.5.5, and Clean 3.5.0; the ANTLR generator plugin is deferred to B5. The official Windows wrapper script also needed a null-target check for an ordinary Maven home directory. These are **resolved for the current build**: the final `clean test` completed with one passing test and zero errors in this session's ignored local cache.

Reference documentation: [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/), [ANTLR Maven plugin](https://www.antlr.org/api/maven-plugin/latest/usage.html), and [JUnit 6 Maven build support](https://docs.junit.org/6.0.3/running-tests/build-support.html).

## B1 review gate

**Satisfied.** Both teammates ran the documented build, Aryan verified a fresh clone and reviewed PR #1, and Hanzila merged it. B2's shared event and decision contracts later merged through PR #2, enabling parallel feature work.
