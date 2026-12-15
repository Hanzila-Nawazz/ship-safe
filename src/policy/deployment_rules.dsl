# Assignment 2: rules for the Secure Deployment Incident Agent.
# Each rule examines one normalized failure event. Higher priority wins;
# equal priorities use file order. Unmatched events escalate by default.

rule MISSING_SECRET priority 100 when kind == "missing_secret" then escalate("A required deployment secret is unavailable. Check the repository or environment secret configuration without exposing its value.");

rule DEPENDENCY_VULNERABILITY priority 100 when kind == "dependency_vulnerability" then escalate("Review the reported dependency and advisory, choose a safe version, and rerun security checks before deployment.");

rule PERMISSION_DENIED priority 95 when kind == "permission_denied" then escalate("Check the workflow token permissions and repository access for the failed operation.");

rule DEPLOY_HEALTH_CHECK_FAILED priority 95 when kind == "health_check_failure" and stage == "deploy" then escalate("The new deployment failed its health check. Inspect service logs and restore the last healthy release if needed.");

rule NETWORK_TIMEOUT priority 70 when kind == "network_timeout" and attempts < 2 then retry(30);

rule API_RATE_LIMIT priority 70 when kind == "api_rate_limit" and attempts < 2 then retry(120);

rule KNOWN_FLAKY_TEST priority 65 when kind == "flaky_test" and knownFlaky == true and attempts < 1 then retry(15);

rule JAVA_FORMAT_VIOLATION priority 60 when kind == "format_violation" and stage == "build" then propose_fix("java_format");

rule COMPILATION_ERROR priority 50 when kind == "compilation_error" then suggest("Read the first compiler error, correct the referenced source or dependency, and rerun the build.");

rule ORDINARY_TEST_FAILURE priority 50 when kind == "test_failure" and knownFlaky == false then suggest("Reproduce the failing test locally, inspect its assertion and recent changes, then rerun the suite.");
