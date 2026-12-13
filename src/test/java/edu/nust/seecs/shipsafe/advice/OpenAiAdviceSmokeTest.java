package edu.nust.seecs.shipsafe.advice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import edu.nust.seecs.shipsafe.advice.IncidentAdviser.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class OpenAiAdviceSmokeTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "SHIPSAFE_RUN_LIVE_ADVICE", matches = "true")
    void requestsAdviceForASyntheticEscalation() {
        var provider = new OpenAiAdviceProvider(
                System.getenv("OPENAI_API_KEY"), System.getenv("SHIPSAFE_OPENAI_MODEL"));
        var decision = IncidentAdviserTest.escalation();
        var event = IncidentAdviserTest.event("Expected Java 17 but found Java 11 during build.");
        var result = new IncidentAdviser(provider).advise(event, decision);
        assertEquals(Status.AVAILABLE, result.status());
        assertSame(decision, result.decision());
        var advice = result.recommendation().orElseThrow();
        System.out.println("Decision: " + result.decision().ruleName() + " / escalate");
        System.out.println("Possible cause: " + advice.possibleCause());
        System.out.println("Next check: " + advice.nextCheck());
        System.out.println("Evidence: " + advice.evidenceQuote());
        System.out.println("Uncertainty: " + advice.uncertainty());
    }
}
