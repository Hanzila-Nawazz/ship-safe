package edu.nust.seecs.shipsafe.policy;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.RuleEngine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Applies an ordered deployment policy to normalized failure events. */
public final class DslRuleEngine implements RuleEngine {
    private final List<PolicyRule> rules;

    /**
     * Creates an evaluator for a complete policy.
     *
     * @param ruleSet immutable policy in source order
     * @throws IllegalArgumentException if the policy is null or has an unbounded retry
     * @implNote Precondition: ruleSet represents a complete policy.
     * Postcondition: the evaluator holds a policy with bounded retries.
     */
    public DslRuleEngine(RuleSet ruleSet) {
        if (ruleSet == null) {
            throw new IllegalArgumentException("rule set must not be null");
        }
        rules = ruleSet.rules();
        for (PolicyRule rule : rules) {
            if (!rule.hasRequiredRetryLimit()) {
                throw new IllegalArgumentException(
                        "retry needs an attempts < limit condition in rule " + rule.name());
            }
        }
    }

    /** {@inheritDoc} */
    @Override
    public Decision evaluate(FailureEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("failure event must not be null");
        }

        PolicyRule winner = null;
        for (PolicyRule rule : rules) {
            // Replace the winner only for a strictly higher priority, preserving file order on ties.
            if ((winner == null || rule.priority() > winner.priority()) && matches(rule.condition(), event)) {
                winner = rule;
            }
        }

        String facts = "kind=%s, stage=%s, attempts=%d, knownFlaky=%s."
                .formatted(event.kind(), event.stage(), event.attempts(), event.knownFlaky());
        if (!event.evidence().isBlank()) {
            facts += " Evidence: " + event.evidence();
        }
        if (winner == null) {
            return new Decision("DEFAULT", new Action.Escalate("Review the failed workflow job."),
                    "No policy rule matched " + facts);
        }
        return new Decision(winner.name(), winner.action(),
                "Matched %s (priority %d) for %s".formatted(winner.name(), winner.priority(), facts));
    }

    private static boolean matches(Condition condition, FailureEvent event) {
        Deque<Condition> pending = new ArrayDeque<>();
        pending.push(condition);
        while (!pending.isEmpty()) {
            Condition next = pending.pop();
            if (next instanceof Condition.And both) {
                pending.push(both.right());
                pending.push(both.left());
            } else if (!matchesComparison(next, event)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesComparison(Condition condition, FailureEvent event) {
        if (condition instanceof Condition.TextEquals comparison) {
            String actual = switch (comparison.field()) {
                case KIND -> event.kind();
                case STAGE -> event.stage();
            };
            return actual.equals(comparison.value());
        }
        if (condition instanceof Condition.AttemptsLessThan comparison) {
            return event.attempts() < comparison.limit();
        }
        if (condition instanceof Condition.AttemptsEquals comparison) {
            return event.attempts() == comparison.value();
        }
        if (condition instanceof Condition.BooleanEquals comparison) {
            return event.knownFlaky() == comparison.value();
        }
        throw new IllegalStateException("Unsupported policy condition: " + condition.getClass().getName());
    }
}
