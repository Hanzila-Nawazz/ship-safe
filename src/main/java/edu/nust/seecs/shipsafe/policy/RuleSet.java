package edu.nust.seecs.shipsafe.policy;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * An immutable collection of policy rules in their original file order.
 *
 * <p>AF: {@code rules} represents the ordered policy rule collection supplied by
 * the parser. Position zero is the first rule in the source file. The collection
 * owns its list; each {@link PolicyRule} and its nested values are immutable.
 *
 * <p>RI: {@code rules} is non-null and non-empty, contains no null elements, and
 * every rule name appears exactly once. Construction rejects invalid input even
 * when Java assertions are disabled. Public methods assert the RI on entry and
 * exit so development runs detect accidental internal corruption.
 */
public final class RuleSet {

    private final List<PolicyRule> rules;

    /**
     * Copies a complete policy in source-file order.
     *
     * @param source non-null, non-empty list of valid rules with unique names
     * @throws IllegalArgumentException if the source violates the RI
     * @implNote Precondition: every rule is an immutable PolicyRule. Postcondition:
     * this collection is independent of later changes to source.
     */
    public RuleSet(List<PolicyRule> source) {
        if (source == null || source.isEmpty()) {
            throw new IllegalArgumentException("rules must be non-null and non-empty");
        }
        Set<String> names = new HashSet<>();
        for (PolicyRule rule : source) {
            if (rule == null) {
                throw new IllegalArgumentException("rules must contain no nulls");
            }
            if (!names.add(rule.name())) {
                throw new IllegalArgumentException("duplicate rule name: " + rule.name());
            }
        }
        this.rules = List.copyOf(source);
        assert checkRep();
    }

    /**
     * Returns the number of rules.
     *
     * @return positive rule count
     * @implNote Precondition: this RuleSet is valid. Postcondition: no state changes.
     */
    public int size() {
        assert checkRep();
        int result = rules.size();
        assert checkRep();
        return result;
    }

    /**
     * Returns the rules in source-file order as an unmodifiable list.
     *
     * @return immutable ordered list of immutable rules
     * @implNote Precondition: this RuleSet is valid. Postcondition: no state changes
     * and callers cannot change the collection through the returned list.
     */
    public List<PolicyRule> rules() {
        assert checkRep();
        List<PolicyRule> result = rules;
        assert checkRep();
        return result;
    }

    /**
     * Looks up a rule by its exact name.
     *
     * @param name non-blank rule name
     * @return the matching rule, or empty when absent
     * @throws IllegalArgumentException if name is null or blank
     * @implNote Precondition: this RuleSet is valid. Postcondition: no state changes.
     */
    public Optional<PolicyRule> findByName(String name) {
        assert checkRep();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("rule name must not be blank");
        }
        Optional<PolicyRule> result = rules.stream().filter(rule -> rule.name().equals(name)).findFirst();
        assert checkRep();
        return result;
    }

    private boolean checkRep() {
        if (rules == null || rules.isEmpty()) {
            return false;
        }
        Set<String> names = new HashSet<>();
        for (PolicyRule rule : rules) {
            if (rule == null) {
                return false;
            }
            if (!names.add(rule.name())) {
                return false;
            }
        }
        return true;
    }
}
