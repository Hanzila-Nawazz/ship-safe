# ShipSafe

ShipSafe is our SE314 Software Construction project: a Java agent for failed GitHub Actions builds and deployments. It will read failure events, evaluate rules written in our small deployment language, retry safe transient problems, propose reviewed repairs for allowlisted fixes, and explain cases that need a developer.

**Current stage: B1 project bootstrap.** The Java build and smoke test work; the log adapter, ANTLR parser, action executor, and full agent are later milestones.

## Quick start

Install JDK 17 or newer. From this directory, run `.\mvnw.cmd clean test` on Windows or `sh ./mvnw clean test` on macOS/Linux. The first run needs internet access to download Maven and dependencies. The test checks that the ten Assignment 2 rules are available to the built application.

After the build, run `java -cp target/classes edu.nust.seecs.shipsafe.ShipSafe` to see the bootstrap message. To check the original Assignment 2 examples, run `java rulesVerifier.java` from `src/assignment2/`.

See `docs/BUILD.md` for setup and troubleshooting, `docs/README.md` for the file map, `docs/PROJECT_CHECKLIST.md` for milestone status, and `docs/TEAM_WORK_PLAN.md` for Hanzila and Aryan's work split.
