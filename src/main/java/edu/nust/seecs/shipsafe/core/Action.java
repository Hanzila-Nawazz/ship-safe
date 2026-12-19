package edu.nust.seecs.shipsafe.core;

/**
 * One of the four actions supported by the Assignment 2 language.
 * An action is a value describing intent; constructing it does not perform a side effect.
 */
public sealed interface Action permits Action.Retry, Action.ProposeFix, Action.Suggest, Action.Escalate {

    /**
     * Requests one bounded retry after a positive delay.
     *
     * @param delaySeconds positive delay before retrying
     */
    record Retry(int delaySeconds) implements Action {
        /**
         * Validates the delay without starting a retry.
         *
         * @param delaySeconds positive delay before retrying
         * @throws IllegalArgumentException if the delay is not positive
         * @implNote Precondition: delay is positive.
         * Postcondition: the delay is positive and no external action has occurred.
         */
        public Retry {
            if (delaySeconds <= 0) {
                throw new IllegalArgumentException("retry delay must be positive");
            }
        }
    }

    /**
     * Requests a reviewed repair PR using a named allowlisted fixer.
     *
     * @param fixerName name of the requested fixer; executor checks the allowlist
     */
    record ProposeFix(String fixerName) implements Action {
        /**
         * Validates the requested fixer name without changing a repository.
         *
         * @param fixerName name of the requested fixer; executor checks the allowlist
         * @throws IllegalArgumentException if the name is blank
         * @implNote Precondition: none. Postcondition: the name is non-blank.
         */
        public ProposeFix {
            if (fixerName == null || fixerName.isBlank()) {
                throw new IllegalArgumentException("fixerName must not be blank");
            }
        }
    }

    /**
     * Gives a developer advice without executing it.
     *
     * @param message developer-facing suggestion
     */
    record Suggest(String message) implements Action {
        /**
         * Validates the suggestion text.
         *
         * @param message developer-facing suggestion
         * @throws IllegalArgumentException if the message is blank
         * @implNote Precondition: none. Postcondition: the message is non-blank.
         */
        public Suggest {
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
        }
    }

    /**
     * Flags the incident for human attention without executing a repair.
     *
     * @param message reason for escalation
     */
    record Escalate(String message) implements Action {
        /**
         * Validates the escalation text.
         *
         * @param message reason for escalation
         * @throws IllegalArgumentException if the message is blank
         * @implNote Precondition: none. Postcondition: the message is non-blank.
         */
        public Escalate {
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
        }
    }
}
