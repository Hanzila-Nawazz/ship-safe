package edu.nust.seecs.shipsafe.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.nust.seecs.shipsafe.core.Action;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleSetTest {

    private static PolicyRule rule(String name, int priority) {
        return new PolicyRule(name, priority,
                new Condition.TextEquals(Condition.TextField.KIND, "network_timeout"),
                new Action.Retry(30));
    }

    @Test
    void preservesFileOrderAndNamesWithoutSelectingAWinner() {
        PolicyRule first = rule("FIRST", 50);
        PolicyRule second = rule("SECOND", 100);
        RuleSet rules = new RuleSet(List.of(first, second));

        assertEquals(List.of(first, second), rules.rules());
        assertEquals(2, rules.size());
        assertSame(second, rules.findByName("SECOND").orElseThrow());
        assertFalse(rules.findByName("ABSENT").isPresent());
    }

    @Test
    void ownsItsCollectionAndExposesNoMutableList() {
        List<PolicyRule> input = new ArrayList<>(List.of(rule("FIRST", 50)));
        RuleSet rules = new RuleSet(input);
        input.clear();

        assertEquals(1, rules.size());
        assertThrows(UnsupportedOperationException.class, () -> rules.rules().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> rules.rules().add(rule("SECOND", 60)));
        assertEquals(1, rules.size());
    }

    @Test
    void privateRepresentationIsFinalAndUnmodifiable() throws ReflectiveOperationException {
        RuleSet rules = new RuleSet(List.of(rule("FIRST", 50)));
        Field storedRules = RuleSet.class.getDeclaredField("rules");
        assertTrue(Modifier.isPrivate(storedRules.getModifiers()));
        assertTrue(Modifier.isFinal(storedRules.getModifiers()));
        storedRules.setAccessible(true);
        List<?> internalList = (List<?>) storedRules.get(rules);

        assertThrows(UnsupportedOperationException.class, internalList::clear);
        assertEquals(1, rules.size());
    }

    @Test
    void rejectsInvalidRuleSetsAndRules() {
        assertThrows(IllegalArgumentException.class, () -> new RuleSet(null));
        assertThrows(IllegalArgumentException.class, () -> new RuleSet(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RuleSet(java.util.Arrays.asList(rule("FIRST", 1), null)));
        assertThrows(IllegalArgumentException.class,
                () -> new RuleSet(List.of(rule("SAME", 1), rule("SAME", 2))));
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyRule(" ", 1,
                        new Condition.BooleanEquals(true), new Action.Retry(30)));
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyRule("VALID", -1,
                        new Condition.BooleanEquals(true), new Action.Retry(30)));
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyRule("VALID", 1, null, new Action.Retry(30)));
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyRule("VALID", 1, new Condition.BooleanEquals(true), null));
    }

    @Test
    void rejectsMalformedConditionsBeforeTheyEnterTheCollection() {
        assertThrows(IllegalArgumentException.class,
                () -> new Condition.TextEquals(null, "build"));
        assertThrows(IllegalArgumentException.class,
                () -> new Condition.TextEquals(Condition.TextField.STAGE, " "));
        assertThrows(IllegalArgumentException.class,
                () -> new Condition.AttemptsLessThan(-1));
        assertThrows(IllegalArgumentException.class,
                () -> new Condition.And(null, new Condition.BooleanEquals(true)));
    }
}
