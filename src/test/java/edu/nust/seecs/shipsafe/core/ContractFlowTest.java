package edu.nust.seecs.shipsafe.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class ContractFlowTest {

    @Test
    void sourceAndEngineCanWorkTogetherBeforeGithubAndAntlrExist() throws IOException {
        FailureSource savedFailure = (repository, runId, jobId) -> new FailureEvent(
                repository, runId, jobId, "network_timeout", "build", 0, false,
                "Dependency download timed out after 30 seconds");
        RuleEngine fakePolicy = event -> new Decision(
                "NETWORK_TIMEOUT", new Action.Retry(30),
                "Known transient failure; no prior retries");

        FailureEvent event = savedFailure.load("example/project", "run-1", "job-2");
        Decision decision = fakePolicy.evaluate(event);

        assertEquals("example/project", event.repository());
        assertEquals("network_timeout", event.kind());
        assertEquals("NETWORK_TIMEOUT", decision.ruleName());
        assertEquals(30, assertInstanceOf(Action.Retry.class, decision.action()).delaySeconds());
    }

    @Test
    void unknownFailureCanBeRepresentedAsSafeDefault() {
        FailureEvent event = new FailureEvent("fixture", "run-3", "job-4",
                "unrecognized_failure", "build", 0, false, "Unknown build failure");
        RuleEngine fakePolicy = ignored -> new Decision("DEFAULT",
                new Action.Escalate("Developer diagnosis required"), "No rule matched");

        Decision decision = fakePolicy.evaluate(event);

        assertEquals("DEFAULT", decision.ruleName());
        assertInstanceOf(Action.Escalate.class, decision.action());
    }

    @Test
    void invalidContractValuesFailAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new FailureEvent(
                "fixture", "run-1", "job-1", "network_timeout", "build", -1, false, "evidence"));
        assertThrows(IllegalArgumentException.class, () -> new Action.Retry(0));
        assertThrows(IllegalArgumentException.class, () -> new Decision(
                "NETWORK_TIMEOUT", null, "reason"));
    }
}
