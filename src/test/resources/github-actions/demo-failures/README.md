# GitHub Actions demo failures

Hanzila copied these step logs from the [ShipSafe failure demo run](https://github.com/Hanzila-Nawazz/ship-safe-failure-demo/actions/runs/48984716873). The jobs deliberately triggered failures on a GitHub Actions runner. The excerpts preserve the shell commands shown before the actual error, which helps test that log recognition uses the error output.

| Log | Job and step | Expected event | Expected policy decision |
| --- | --- | --- | --- |
| `compile-failure.log` | `compile-failure` / Compile Java | `compilation_error`, `build` | `COMPILATION_ERROR` / suggest |
| `test-failure.log` | `test-failure` / Run a Java test | `test_failure`, `test`, `knownFlaky=false` | `ORDINARY_TEST_FAILURE` / suggest |
| `missing-deploy-setting.log` | `missing-deploy-setting` / Validate deployment settings | `missing_secret`, `deploy` | `MISSING_SECRET` / escalate |

The missing deployment setting message comes from the demo script. It is evidence for that workflow's convention. An exit code of 1 can accompany any of these failures. The `echo` command in the printed script also contains the missing-setting message, so it is useful to test a command-only excerpt separately from the actual error when implementing C1.
