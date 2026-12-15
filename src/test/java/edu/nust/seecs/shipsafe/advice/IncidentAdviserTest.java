package edu.nust.seecs.shipsafe.advice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.nust.seecs.shipsafe.advice.AdviceProvider.Recommendation;
import edu.nust.seecs.shipsafe.advice.IncidentAdviser.Status;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.policy.DslParser;
import edu.nust.seecs.shipsafe.policy.DslRuleEngine;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class IncidentAdviserTest {
    private static final String ASSERTION = "java.lang.AssertionError: Expected 5 but was 4";

    @Test
    void linksAdviceToACapturedLogAndPreservesThePolicyDecision() throws IOException {
        String captured = resource("/github-actions/demo-failures/test-failure.log");
        String excerpt = captured.lines().filter(line -> line.startsWith("Exception in thread "))
                .findFirst().orElseThrow();
        // Model a failure whose classifier has not assigned a known kind.
        FailureEvent event = event(excerpt);
        var parsed = new DslParser().parse(resource("/policies/deployment_rules.dsl"));
        Decision decision = new DslRuleEngine(parsed.ruleSet().orElseThrow()).evaluate(event);
        var adviser = new IncidentAdviser(request -> {
            assertEquals(excerpt, request.evidence());
            assertEquals("test-failure", request.jobId());
            return new Recommendation("A test assertion failed.", "Check the expected test result.",
                    ASSERTION, "The log does not explain which result was intended.");
        });

        var result = adviser.advise(event, decision);

        assertEquals(Status.AVAILABLE, result.status());
        assertEquals(ASSERTION, result.recommendation().orElseThrow().evidenceQuote());
        assertSame(decision, result.decision());
        assertEquals("DEFAULT", result.decision().ruleName());
        assertTrue(result.decision().action() instanceof Action.Escalate);
    }

    @Test
    void skipsModelForNonEscalationsAndBlankEvidence() {
        var adviser = new IncidentAdviser(request -> {
            throw new AssertionError("The model should not be called");
        });
        Decision retry = new Decision("NETWORK_TIMEOUT", new Action.Retry(30), "Transient failure");
        assertEquals(Status.NOT_APPLICABLE, adviser.advise(event("evidence"), retry).status());
        assertEquals(Status.NO_EVIDENCE, adviser.advise(event("  "), escalation()).status());
    }

    @Test
    void rejectsAnEvidenceQuoteOutsideTheExcerptSentToTheProvider() {
        var adviser = new IncidentAdviser(request -> {
            assertTrue(request.evidence().length() <= IncidentAdviser.MAX_EVIDENCE_CHARS);
            assertFalse(request.evidence().contains("invented evidence"));
            return new Recommendation("Unknown cause.", "Check the error.", "invented evidence", "Uncertain.");
        });

        var result = adviser.advise(event("x".repeat(5_000) + "invented evidence"), escalation());

        assertEquals(Status.UNGROUNDED, result.status());
        assertTrue(result.recommendation().isEmpty());
    }

    @Test
    void unavailableModelLeavesEscalationInForce() {
        Decision decision = escalation();
        var adviser = new IncidentAdviser(request -> {
            throw new IOException("Provider unavailable");
        });
        var result = adviser.advise(event(ASSERTION), decision);

        assertEquals(Status.PROVIDER_UNAVAILABLE, result.status());
        assertSame(decision, result.decision());
        assertTrue(result.recommendation().isEmpty());
    }

    @Test
    void recommendationTextCannotTurnEscalationIntoAnAction() {
        Decision decision = escalation();
        var adviser = new IncidentAdviser(request ->
                new Recommendation("The job failed.", "Retry immediately.", ASSERTION, "Cause uncertain."));

        var result = adviser.advise(event(ASSERTION), decision);

        assertEquals(Status.AVAILABLE, result.status());
        assertSame(decision, result.decision());
        assertTrue(result.decision().action() instanceof Action.Escalate);
    }

    static Decision escalation() {
        return new Decision("DEFAULT", new Action.Escalate("Investigate the failed job."), "No rule matched");
    }

    static FailureEvent event(String evidence) {
        return new FailureEvent("fixture", "demo-run", "test-failure",
                "unrecognized_failure", "test", 0, false, evidence);
    }

    private static String resource(String path) throws IOException {
        try (var input = IncidentAdviserTest.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IOException("Missing test resource: " + path);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
