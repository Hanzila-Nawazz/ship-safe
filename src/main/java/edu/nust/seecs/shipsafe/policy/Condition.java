package edu.nust.seecs.shipsafe.policy;

/**
 * An immutable condition tree for the accepted Assignment 2 comparisons.
 * B5 constructs these values from DSL text; B6 interprets them against an event.
 */
public sealed interface Condition permits Condition.TextEquals,
        Condition.AttemptsLessThan, Condition.AttemptsEquals,
        Condition.BooleanEquals, Condition.And {

    /** Text fields supported by the submitted rules. */
    enum TextField {
        /** Failure category. */
        KIND,
        /** Pipeline stage. */
        STAGE
    }

    /**
     * Tests a text field for equality with a non-blank value.
     *
     * @param field the kind or stage field
     * @param value the expected text
     */
    record TextEquals(TextField field, String value) implements Condition {
        /**
         * Validates a text comparison.
         *
         * @param field the kind or stage field
         * @param value the expected text
         * @throws IllegalArgumentException if the field is null or the value is blank
         * @implNote Precondition: none. Postcondition: both components are valid and immutable.
         */
        public TextEquals {
            if (field == null || value == null || value.isBlank()) {
                throw new IllegalArgumentException("text comparison needs a field and value");
            }
        }
    }

    /**
     * Tests whether the number of previous attempts is below a limit.
     *
     * @param limit non-negative exclusive upper bound
     */
    record AttemptsLessThan(int limit) implements Condition {
        /**
         * Validates the retry comparison limit.
         *
         * @param limit non-negative exclusive upper bound
         * @throws IllegalArgumentException if the limit is negative
         * @implNote Precondition: none. Postcondition: limit is non-negative.
         */
        public AttemptsLessThan {
            if (limit < 0) {
                throw new IllegalArgumentException("attempt limit must not be negative");
            }
        }
    }

    /**
     * Tests whether the number of previous attempts equals a value.
     *
     * @param value non-negative expected count
     */
    record AttemptsEquals(int value) implements Condition {
        /**
         * Validates the expected retry count.
         *
         * @param value non-negative expected count
         * @throws IllegalArgumentException if the value is negative
         * @implNote Precondition: none. Postcondition: value is non-negative.
         */
        public AttemptsEquals {
            if (value < 0) {
                throw new IllegalArgumentException("attempt count must not be negative");
            }
        }
    }

    /**
     * Tests the knownFlaky field for equality.
     *
     * @param value the expected boolean value
     */
    record BooleanEquals(boolean value) implements Condition { }

    /**
     * Requires both child conditions to hold.
     *
     * @param left first condition
     * @param right second condition
     */
    record And(Condition left, Condition right) implements Condition {
        /**
         * Validates the two child conditions.
         *
         * @param left first condition
         * @param right second condition
         * @throws IllegalArgumentException if either child is null
         * @implNote Precondition: none. Postcondition: both children are non-null immutable values.
         */
        public And {
            if (left == null || right == null) {
                throw new IllegalArgumentException("and needs two conditions");
            }
        }
    }
}
