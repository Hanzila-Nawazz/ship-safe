package edu.nust.seecs.shipsafe.policy;

import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph;

import org.junit.jupiter.api.Test;

import static edu.nust.seecs.shipsafe.diagnosis.WorkflowGraph.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class LongPolicyRegressionTest {
    @Test
    void longValidAndChainDoesNotOverflowEvaluatorStack() {
        String source = "rule LONG priority 1 when attempts == 0"
                + " and attempts == 0".repeat(10_000) + " then suggest(\"check\");";
        var parsed = new DslParser().parse(source);
        assertTrue(parsed.success(), () -> parsed.diagnostics().toString());
        var engine = new DslRuleEngine(parsed.ruleSet().orElseThrow());
        var event = new FailureEvent("fixture", "1", "build", "unknown", "build", 0, false, "error");
        assertEquals("LONG", assertDoesNotThrow(() -> engine.evaluate(event)).ruleName());
    }
}
