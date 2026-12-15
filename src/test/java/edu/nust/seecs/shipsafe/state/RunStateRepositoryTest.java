package edu.nust.seecs.shipsafe.state;

import edu.nust.seecs.shipsafe.core.Action;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunStateRepositoryTest {

    @Test
    void rejectsInvalidKeysActionsAndOutcomes() {
        RunStateRepository repo = new RunStateRepository();
        RunKey key = new RunKey("owner/repo", "1001");

        assertThrows(IllegalArgumentException.class, () -> new RunKey(" ", "1001"));
        assertThrows(IllegalArgumentException.class, () -> new RunKey("owner/repo", ""));
        assertThrows(IllegalArgumentException.class, () -> repo.markObserved(null));
        assertThrows(IllegalArgumentException.class, () -> repo.claim(null, "retry"));
        assertThrows(IllegalArgumentException.class, () -> repo.claim(key, "  "));
        assertThrows(IllegalArgumentException.class, () -> repo.record(null));
        assertThrows(IllegalArgumentException.class, () -> repo.find(null));
        assertThrows(IllegalArgumentException.class, () -> new ActionOutcome(
                key, " ", new Action.Retry(30), RunStatus.RETRY_REQUESTED, "retry", Instant.now()));
    }

    @Test
    void claimIsAtomicPerRunAndActionKey() {
        RunStateRepository repo = new RunStateRepository();
        RunKey key = new RunKey("owner/repo", "2002");

        assertTrue(repo.claim(key, "retry"));
        assertFalse(repo.claim(key, "retry"));
        assertFalse(repo.claim(key, "  retry  "));
        assertTrue(repo.claim(key, "propose_fix:java_format"));

        RunState state = repo.find(key).orElseThrow();
        assertEquals(RunStatus.ACTION_CLAIMED, state.status());
        assertEquals(Set.of("retry", "propose_fix:java_format"), state.claimedActionKeys());
    }

    @Test
    void recordUpdatesStatusAndSanitizesOutcomeSummary() {
        RunStateRepository repo = new RunStateRepository();
        RunKey key = new RunKey("owner/repo", "3003");
        repo.markObserved(key);

        repo.record(new ActionOutcome(
                key,
                "NETWORK_TIMEOUT",
                new Action.Retry(30),
                RunStatus.RETRY_REQUESTED,
                "Triggered retry with token ghp_secret1234567890",
                Instant.now()));
        repo.record(new ActionOutcome(
                key,
                "NETWORK_TIMEOUT",
                new Action.Retry(30),
                RunStatus.RESOLVED,
                "Follow-up run passed",
                Instant.now()));

        RunState state = repo.find(key).orElseThrow();
        assertEquals(RunStatus.RESOLVED, state.status());
        assertEquals(2, state.outcomes().size());
        assertFalse(state.outcomes().get(0).summary().contains("ghp_secret1234567890"));
    }

    @Test
    void snapshotsExposeNoInternalRepresentation() {
        RunStateRepository repo = new RunStateRepository();
        RunKey key = new RunKey("owner/repo", "4004");
        repo.claim(key, "retry");
        repo.record(new ActionOutcome(
                key,
                "API_RATE_LIMIT",
                new Action.Retry(120),
                RunStatus.RETRY_REQUESTED,
                "Scheduled retry",
                Instant.now()));

        RunState snapshot = repo.find(key).orElseThrow();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.claimedActionKeys().add("tamper"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.outcomes().clear());

        Map<RunKey, RunState> all = repo.snapshotAll();
        assertThrows(UnsupportedOperationException.class, () -> all.put(new RunKey("a/b", "1"), snapshot));

        Set<String> callerSet = new HashSet<>(Set.of("retry"));
        List<ActionOutcome> callerList = new ArrayList<>(snapshot.outcomes());
        RunState isolated = new RunState(key, RunStatus.RETRY_REQUESTED, callerSet, callerList);
        callerSet.add("mutated");
        callerList.clear();

        assertEquals(Set.of("retry"), isolated.claimedActionKeys());
        assertEquals(1, isolated.outcomes().size());
    }
}
