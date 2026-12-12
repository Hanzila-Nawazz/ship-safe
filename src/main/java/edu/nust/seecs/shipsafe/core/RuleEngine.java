package edu.nust.seecs.shipsafe.core;

/**
 * Applies parsed DSL rules to one normalized event without external side effects.
 * The real ANTLR-backed implementation belongs to B5 and B6.
 */
@FunctionalInterface
public interface RuleEngine {

    /**
     * Chooses the highest-priority matching rule, breaking ties by file order.
     *
     * @param event valid, sanitized failure event
     * @return a typed decision; unmatched events yield DEFAULT escalation
     * @throws IllegalArgumentException if event is null
     * @implNote Precondition: the engine has a valid parsed policy and event is non-null.
     * Postcondition: no external action has occurred and the event is unchanged.
     */
    Decision evaluate(FailureEvent event);
}
