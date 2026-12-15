package edu.nust.seecs.shipsafe.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class DslRuleEngineTest {
    @Test
    void matchesAllFifteenSubmittedExamplesThroughTheRealParser() throws IOException {
        var examples = Files.readAllLines(Path.of("src/policy/policy_examples.tsv"));
        assertEquals(16, examples.size());
        DslRuleEngine engine = bundledEngine();

        for (String line : examples.subList(1, examples.size())) {
            String[] fields = line.split("\t", -1);
            Decision decision = engine.evaluate(event(fields[1], fields[2],
                    Integer.parseInt(fields[3]), Boolean.parseBoolean(fields[4])));
            assertEquals(fields[5], decision.ruleName(), fields[0]);
            Class<? extends Action> actionType = switch (fields[6]) {
                case "retry" -> Action.Retry.class;
                case "propose_fix" -> Action.ProposeFix.class;
                case "suggest" -> Action.Suggest.class;
                case "escalate" -> Action.Escalate.class;
                default -> throw new AssertionError("Unknown fixture action " + fields[6]);
            };
            assertInstanceOf(actionType, decision.action(), fields[0]);
            assertTrue(decision.reason().contains("Saved failure evidence"), fields[0]);
        }
    }

    @Test
    void enforcesRetryBoundaryAndPreservesTheConfiguredDelay() throws IOException {
        DslRuleEngine engine = bundledEngine();
        Decision allowed = engine.evaluate(event("network_timeout", "build", 1, false));
        Decision exhausted = engine.evaluate(event("network_timeout", "build", 2, false));

        assertEquals(new Action.Retry(30), allowed.action());
        assertEquals("DEFAULT", exhausted.ruleName());
        assertInstanceOf(Action.Escalate.class, exhausted.action());
    }

    @Test
    void checksStageAsWellAsFailureKind() throws IOException {
        DslRuleEngine engine = bundledEngine();
        String kind = "health_check_failure";
        assertEquals("DEPLOY_HEALTH_CHECK_FAILED",
                engine.evaluate(event(kind, "deploy", 0, false)).ruleName());
        assertEquals("DEFAULT", engine.evaluate(event(kind, "build", 0, false)).ruleName());
    }

    @Test
    void choosesHigherPriorityAndUsesFileOrderForTies() {
        String first = "rule FIRST priority 5 when kind == \"x\" then suggest(\"first\");\n";
        String higher = "rule HIGHER priority 10 when kind == \"x\" then escalate(\"higher\");\n";
        String tied = "rule TIED priority 5 when kind == \"x\" then escalate(\"tied\");\n";
        FailureEvent event = event("x", "build", 0, false);

        Decision winner = engine(first + higher).evaluate(event);
        assertEquals("HIGHER", winner.ruleName());
        assertEquals(new Action.Escalate("higher"), winner.action());
        assertEquals("FIRST", engine(first + tied).evaluate(event).ruleName());
        assertEquals("TIED", engine(tied + first).evaluate(event).ruleName());
    }

    @Test
    void requiresBothIntegerEqualityAndTheBooleanCondition() {
        DslRuleEngine engine = engine("""
                rule EXACT priority 1 when attempts == 0 and knownFlaky == true then suggest("check");
                """);

        assertEquals("EXACT", engine.evaluate(event("x", "test", 0, true)).ruleName());
        assertEquals("DEFAULT", engine.evaluate(event("x", "test", 1, true)).ruleName());
        assertEquals("DEFAULT", engine.evaluate(event("x", "test", 0, false)).ruleName());
        assertThrows(IllegalArgumentException.class, () -> engine.evaluate(null));
    }

    @Test
    void rejectsAnUnboundedRetryEvenWhenTheRuleBypassesTheParser() {
        var rule = new PolicyRule("UNBOUNDED", 1,
                new Condition.AttemptsEquals(0), new Action.Retry(30));
        assertThrows(IllegalArgumentException.class,
                () -> new DslRuleEngine(new RuleSet(List.of(rule))));
    }

    private static FailureEvent event(String kind, String stage, int attempts, boolean knownFlaky) {
        return new FailureEvent("fixture", "run-1", "job-1", kind, stage, attempts, knownFlaky,
                "Saved failure evidence");
    }

    private static DslRuleEngine bundledEngine() throws IOException {
        try (var input = DslRuleEngineTest.class.getResourceAsStream("/policies/deployment_rules.dsl")) {
            if (input == null) {
                throw new IOException("Missing bundled policy");
            }
            return engine(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static DslRuleEngine engine(String source) {
        ParseResult parsed = new DslParser().parse(source);
        assertTrue(parsed.success(), () -> parsed.diagnostics().toString());
        return new DslRuleEngine(parsed.ruleSet().orElseThrow());
    }
}
