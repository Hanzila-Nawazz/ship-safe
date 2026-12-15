package edu.nust.seecs.shipsafe.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.nust.seecs.shipsafe.core.Action;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class DslParserTest {

    private final DslParser parser = new DslParser();

    @Test
    void parsesTheTenSubmittedRulesWithoutChangingTheirOrderOrMeaning() throws IOException {
        String source;
        try (var stream = getClass().getResourceAsStream("/policies/deployment_rules.dsl")) {
            if (stream == null) {
                throw new IOException("submitted DSL resource missing");
            }
            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        ParseResult result = parser.parse(source);
        assertTrue(result.success(), () -> result.diagnostics().toString());
        RuleSet rules = result.ruleSet().orElseThrow();
        assertEquals(10, rules.size());
        assertEquals(List.of("MISSING_SECRET", "DEPENDENCY_VULNERABILITY", "PERMISSION_DENIED",
                "DEPLOY_HEALTH_CHECK_FAILED", "NETWORK_TIMEOUT", "API_RATE_LIMIT",
                "KNOWN_FLAKY_TEST", "JAVA_FORMAT_VIOLATION", "COMPILATION_ERROR",
                "ORDINARY_TEST_FAILURE"), rules.rules().stream().map(PolicyRule::name).toList());
        assertEquals(100, rules.rules().get(0).priority());
        assertInstanceOf(Action.Escalate.class, rules.rules().get(0).action());
        assertEquals(30, assertInstanceOf(Action.Retry.class,
                rules.findByName("NETWORK_TIMEOUT").orElseThrow().action()).delaySeconds());
        assertEquals("java_format", assertInstanceOf(Action.ProposeFix.class,
                rules.findByName("JAVA_FORMAT_VIOLATION").orElseThrow().action()).fixerName());
        assertInstanceOf(Action.Suggest.class,
                rules.findByName("ORDINARY_TEST_FAILURE").orElseThrow().action());
        assertInstanceOf(Condition.And.class,
                rules.findByName("KNOWN_FLAKY_TEST").orElseThrow().condition());
    }

    @Test
    void supportsTheDocumentedIntegerEqualityCondition() {
        ParseResult result = parser.parse(
                "rule EXACT priority 1 when attempts == 0 then suggest(\"Check run\");");

        assertTrue(result.success(), () -> result.diagnostics().toString());
        assertInstanceOf(Condition.AttemptsEquals.class,
                result.ruleSet().orElseThrow().rules().get(0).condition());
    }

    @Test
    void returnsLineAndColumnForMalformedSyntaxAndKeepsRunning() {
        String invalid = "# comment\nrule BAD priority 1 when kind == \"x\" then suggest(\"help\")\n";
        ParseResult failure = parser.parse(invalid);
        ParseResult next = parser.parse(
                "rule GOOD priority 1 when knownFlaky == false then suggest(\"help\");");

        assertFalse(failure.success());
        assertTrue(failure.ruleSet().isEmpty());
        assertEquals(2, failure.diagnostics().get(0).line());
        assertTrue(failure.diagnostics().get(0).column() > 0);
        assertTrue(next.success());
    }

    @Test
    void rejectsTypeMismatchUnknownActionAndUnterminatedString() {
        assertInvalid("rule BAD priority 1 when kind == true then suggest(\"help\");");
        assertInvalid("rule BAD priority 1 when stage < 2 then suggest(\"help\");");
        assertInvalid("rule BAD priority 1 when kind == \"x\" then delete_repo(\"x\");");
        assertInvalid("rule BAD priority 1 when kind == \"x\" then suggest(\"help);");
    }

    @Test
    void rejectsDuplicateNamesUnsafeRetriesAndUnknownFixers() {
        String one = "rule SAME priority 1 when kind == \"x\" then suggest(\"help\");";
        assertInvalid(one + "\n" + one);
        assertInvalid("rule RETRY priority 1 when kind == \"x\" then retry(30);");
        assertInvalid("rule RETRY priority 1 when attempts < 2 then retry(0);");
        assertInvalid("rule FIX priority 1 when kind == \"x\" then propose_fix(\"unknown\");");
    }

    @Test
    void rejectsEmptyInputAndOverflowingNumbersWithoutThrowing() {
        assertInvalid("# only a comment\n");
        assertInvalid("rule HUGE priority 999999999999999999999 when kind == \"x\" then suggest(\"help\");");
        assertInvalid("rule HUGE priority 1 when attempts < 999999999999999999999 then retry(30);");
    }

    private void assertInvalid(String source) {
        ParseResult result = parser.parse(source);
        assertFalse(result.success(), () -> "unexpected success for: " + source);
        assertTrue(result.ruleSet().isEmpty());
        assertFalse(result.diagnostics().isEmpty());
        assertTrue(result.diagnostics().stream().allMatch(d -> d.line() > 0 && d.column() > 0));
    }
}
