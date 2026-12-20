package edu.nust.seecs.shipsafe.state;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Thread-safe repository ADT tracking per-run action claims, lifecycle status,
 * and audit outcomes.
 *
 * <p>AF: {@code states} maps each tracked {@link RunKey} to its mutable internal
 * entry containing the current {@link RunStatus}, the set of claimed action keys
 * (such as {@code retry} or {@code propose_fix:java_format}), and the ordered list
 * of {@link ActionOutcome} audit records.
 *
 * <p>RI:
 * <ul>
 *   <li>{@code states} is non-null and contains no null keys or null entries.</li>
 *   <li>For every entry, {@code entry.runKey.equals(key)} and {@code entry.status != null}.</li>
 *   <li>Every entry's {@code claimedActionKeys} is non-null and contains no null or blank strings.</li>
 *   <li>Every entry's {@code outcomes} is non-null, contains no nulls, and every outcome's
 *       {@code runKey()} equals {@code entry.runKey}.</li>
 *   <li>If {@code entry.outcomes} is non-empty, {@code entry.status} equals the last outcome's status;
 *       if empty, {@code entry.status} is {@link RunStatus#OBSERVED} or {@link RunStatus#ACTION_CLAIMED}.</li>
 * </ul>
 *
 * <p>All public methods are guarded by the repository monitor ({@code synchronized}) so
 * concurrent workers cannot claim the same action key twice or observe torn state, and
 * return immutable snapshots with no representation exposure.
 */
public final class RunStateRepository {

    private final Map<RunKey, MutableRunEntry> states = new HashMap<>();

    /**
     * Creates an empty run-state repository.
     * @implNote Precondition: none. Postcondition: repository is empty.
     */
    public RunStateRepository() {
        assert checkRep();
    }

    /**
     * Marks a run as observed if it has not been seen before.
     *
     * @param runKey non-null run identifier
     * @return immutable snapshot of the run state after observation
     * @throws IllegalArgumentException if {@code runKey} is null
     * @implNote Precondition: {@code runKey != null}. Postcondition: the repository
     * contains an entry for {@code runKey}.
     */
    public synchronized RunState markObserved(RunKey runKey) {
        assert checkRep();
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        MutableRunEntry entry = states.computeIfAbsent(runKey, MutableRunEntry::new);
        RunState snapshot = entry.toSnapshot();
        assert checkRep();
        return snapshot;
    }

    /**
     * Atomically claims an action key for a run so only one worker can execute it.
     *
     * @param runKey non-null run identifier
     * @param actionKey non-blank action key (e.g. {@code "retry"} or {@code "propose_fix:java_format"})
     * @return {@code true} if the claim succeeded; {@code false} if already claimed
     * @throws IllegalArgumentException if {@code runKey} is null or {@code actionKey} is blank
     * @implNote Precondition: valid {@code runKey} and non-blank {@code actionKey}.
     * Postcondition: {@code actionKey} is present in the run's claimed set and no second
     * caller can observe {@code true} for the same {@code (runKey, actionKey)}.
     */
    public synchronized boolean claim(RunKey runKey, String actionKey) {
        assert checkRep();
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        if (actionKey == null || actionKey.isBlank()) {
            throw new IllegalArgumentException("actionKey must not be blank");
        }
        String normalizedKey = actionKey.strip();
        MutableRunEntry entry = states.computeIfAbsent(runKey, MutableRunEntry::new);
        boolean claimed = entry.claimedActionKeys.add(normalizedKey);
        if (claimed && entry.outcomes.isEmpty()) {
            entry.status = RunStatus.ACTION_CLAIMED;
        }
        assert checkRep();
        return claimed;
    }

    /**
     * Records an action outcome for a run and updates its current status.
     *
     * @param outcome non-null immutable outcome to append
     * @throws IllegalArgumentException if {@code outcome} is null
     * @implNote Precondition: {@code outcome != null}. Postcondition: {@code outcome} is
     * appended to the run's audit history and the run's status matches {@code outcome.status()}.
     */
    public synchronized void record(ActionOutcome outcome) {
        assert checkRep();
        if (outcome == null) {
            throw new IllegalArgumentException("outcome must not be null");
        }
        MutableRunEntry entry = states.computeIfAbsent(outcome.runKey(), MutableRunEntry::new);
        entry.outcomes.add(outcome);
        entry.status = outcome.status();
        assert checkRep();
    }

    /**
     * Returns an immutable snapshot of the state for {@code runKey}, if present.
     *
     * @param runKey non-null run identifier
     * @return optional immutable {@link RunState}
     * @throws IllegalArgumentException if {@code runKey} is null
     * @implNote Precondition: {@code runKey != null}. Postcondition: repository state is unchanged.
     */
    public synchronized Optional<RunState> find(RunKey runKey) {
        assert checkRep();
        if (runKey == null) {
            throw new IllegalArgumentException("runKey must not be null");
        }
        Optional<RunState> result = Optional.ofNullable(states.get(runKey)).map(MutableRunEntry::toSnapshot);
        assert checkRep();
        return result;
    }

    /**
     * Returns an unmodifiable snapshot of all tracked runs.
     *
     * @return immutable map of {@link RunKey} to {@link RunState}
     * @implNote Precondition: repository is valid. Postcondition: repository state is unchanged
     * and callers cannot mutate internal collections through the returned map.
     */
    public synchronized Map<RunKey, RunState> snapshotAll() {
        assert checkRep();
        Map<RunKey, RunState> copy = new HashMap<>();
        for (Map.Entry<RunKey, MutableRunEntry> entry : states.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().toSnapshot());
        }
        Map<RunKey, RunState> result = Map.copyOf(copy);
        assert checkRep();
        return result;
    }

    /**
     * Returns the number of tracked runs.
     *
     * @return non-negative run count
     * @implNote Precondition: none. Postcondition: returns the count at the monitor-protected observation.
     */
    public synchronized int size() {
        assert checkRep();
        int count = states.size();
        assert checkRep();
        return count;
    }

    private boolean checkRep() {
        if (states == null) {
            return false;
        }
        for (Map.Entry<RunKey, MutableRunEntry> mapEntry : states.entrySet()) {
            RunKey key = mapEntry.getKey();
            MutableRunEntry entry = mapEntry.getValue();
            if (key == null || entry == null || !key.equals(entry.runKey)) {
                return false;
            }
            if (entry.status == null || entry.claimedActionKeys == null || entry.outcomes == null) {
                return false;
            }
            for (String actionKey : entry.claimedActionKeys) {
                if (actionKey == null || actionKey.isBlank()) {
                    return false;
                }
            }
            for (ActionOutcome outcome : entry.outcomes) {
                if (outcome == null || !key.equals(outcome.runKey())) {
                    return false;
                }
            }
            if (!entry.outcomes.isEmpty()) {
                ActionOutcome last = entry.outcomes.get(entry.outcomes.size() - 1);
                if (entry.status != last.status()) {
                    return false;
                }
            } else if (entry.status != RunStatus.OBSERVED && entry.status != RunStatus.ACTION_CLAIMED) {
                return false;
            }
        }
        return true;
    }

    private static final class MutableRunEntry {
        private final RunKey runKey;
        private RunStatus status;
        private final Set<String> claimedActionKeys;
        private final List<ActionOutcome> outcomes;

        private MutableRunEntry(RunKey runKey) {
            this.runKey = runKey;
            this.status = RunStatus.OBSERVED;
            this.claimedActionKeys = new HashSet<>();
            this.outcomes = new ArrayList<>();
        }

        private RunState toSnapshot() {
            return new RunState(runKey, status, claimedActionKeys, outcomes);
        }
    }
}
