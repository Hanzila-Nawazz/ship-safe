package edu.nust.seecs.shipsafe.execution;

import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.util.Map;

/**
 * Deterministic, allowlisted code fixer that produces candidate file updates
 * for a {@link edu.nust.seecs.shipsafe.core.Action.ProposeFix} decision.
 */
public interface AllowlistedFixer {

    /**
     * Returns the unique fixer name matching the DSL {@code propose_fix("...")} argument.
     *
     * @return non-blank fixer name
     */
    String name();

    /**
     * Applies deterministic repairs to the provided candidate source files without
     * mutating any repository directly.
     *
     * @param event failure event triggering the repair
     * @param sourceFiles map of relative path to original file content
     * @return immutable {@link FixProposal} containing updated file contents
     */
    FixProposal prepareFix(FailureEvent event, Map<String, String> sourceFiles);
}
