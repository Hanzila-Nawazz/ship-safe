package edu.nust.seecs.shipsafe.advice;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdviserRegressionTest {
    @Test
    void optionalProviderRuntimeErrorPreservesPolicyDecision() {
        var decision = new Decision("DEFAULT", new Action.Escalate("Investigate"), "unknown failure");
        var event = new FailureEvent("fixture", "1", "build", "unknown", "build", 0, false, "error");
        var adviser = new IncidentAdviser(request -> {
            throw new IllegalStateException("Provider internal error");
        });
        var result = assertDoesNotThrow(() -> adviser.advise(event, decision));
        assertEquals(IncidentAdviser.Status.PROVIDER_UNAVAILABLE, result.status());
        assertSame(decision, result.decision());
    }
}
