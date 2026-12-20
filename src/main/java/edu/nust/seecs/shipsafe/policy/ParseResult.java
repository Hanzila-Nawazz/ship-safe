package edu.nust.seecs.shipsafe.policy;

import java.util.List;
import java.util.Optional;

/**
 * Either a complete parsed policy or diagnostics; a partial policy is never returned.
 *
 * @param ruleSet complete policy when parsing succeeds
 * @param diagnostics immutable list of problems when parsing fails
 */
public record ParseResult(Optional<RuleSet> ruleSet, List<ParseDiagnostic> diagnostics) {

    /**
     * Checks that success and failure cannot be represented at the same time.
     *
     * @param ruleSet complete policy when parsing succeeds
     * @param diagnostics immutable list of problems when parsing fails
     * @throws IllegalArgumentException if the result is incomplete or contradictory
     * @implNote Precondition: none. Postcondition: exactly one of a policy or diagnostics exists.
     */
    public ParseResult {
        if (ruleSet == null || diagnostics == null) {
            throw new IllegalArgumentException("parse result components must not be null");
        }
        diagnostics = List.copyOf(diagnostics);
        if ((ruleSet.isPresent() && !diagnostics.isEmpty())
                || (ruleSet.isEmpty() && diagnostics.isEmpty())) {
            throw new IllegalArgumentException("parse result needs either rules or diagnostics");
        }
    }

    /**
     * Reports whether a complete policy was produced.
     *
     * @return true only when no diagnostics exist and the rule set is present
     * @implNote Precondition: this result is valid. Postcondition: no state changes.
     */
    public boolean success() {
        return ruleSet.isPresent();
    }
}
