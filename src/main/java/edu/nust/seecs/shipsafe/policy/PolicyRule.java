package edu.nust.seecs.shipsafe.policy;

import edu.nust.seecs.shipsafe.core.Action;

/**
 * One immutable policy rule. Its position in a {@link RuleSet} is its file order.
 *
 * @param name unique, non-blank rule name within a rule set
 * @param priority non-negative priority; higher values take precedence in B6
 * @param condition immutable condition tree
 * @param action immutable action value; construction performs no action
 */
public record PolicyRule(String name, int priority, Condition condition, Action action) {

    /**
     * Rejects an incomplete rule before it can enter a rule set.
     *
     * @throws IllegalArgumentException if any component is invalid
     * @implNote Precondition: none. Postcondition: the rule is an immutable, valid value.
     */
    public PolicyRule {
        if (name == null || name.isBlank() || priority < 0 || condition == null || action == null) {
            throw new IllegalArgumentException("rule needs name, priority, condition, and action");
        }
    }

    boolean hasRequiredRetryLimit() {
        return !(action instanceof Action.Retry) || hasAttemptLimit(condition);
    }

    private static boolean hasAttemptLimit(Condition condition) {
        if (condition instanceof Condition.And both) {
            return hasAttemptLimit(both.left()) || hasAttemptLimit(both.right());
        }
        return condition instanceof Condition.AttemptsLessThan;
    }
}
