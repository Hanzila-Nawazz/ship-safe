package edu.nust.seecs.shipsafe.advice;

import java.io.IOException;

/** Supplies developer-facing advice from a limited set of incident details. */
@FunctionalInterface
public interface AdviceProvider {
    /**
     * Requests advice without performing a repository action.
     *
     * @param request bounded incident summary with sanitized evidence
     * @return proposed cause, next check, evidence quote, and uncertainty
     * @throws IOException if the provider cannot return usable advice
     * @throws InterruptedException if the request is interrupted
     * @implNote Precondition: the caller has sanitized the supplied incident details.
     * Postcondition: the provider response is advisory text.
     */
    Recommendation recommend(Request request) throws IOException, InterruptedException;

    /**
     * The incident details passed to the provider.
     *
     * @param jobId identifier of the affected job
     * @param kind classified failure or unknown kind
     * @param stage stage of the workflow
     * @param escalationMessage developer message from the policy decision
     * @param evidence bounded, sanitized excerpt
     */
    record Request(String jobId, String kind, String stage, String escalationMessage, String evidence) { }

    /**
     * A text recommendation for developer review.
     *
     * @param possibleCause possible explanation for the failure
     * @param nextCheck concrete check for the developer
     * @param evidenceQuote exact excerpt from the provider request
     * @param uncertainty what the available evidence leaves open
     */
    record Recommendation(String possibleCause, String nextCheck, String evidenceQuote, String uncertainty) {
        /**
         * Validates the text fields in the recommendation.
         *
         * @param possibleCause possible explanation for the failure
         * @param nextCheck concrete check for the developer
         * @param evidenceQuote exact excerpt from the provider request
         * @param uncertainty what the available evidence leaves open
         * @throws IllegalArgumentException if any field is blank or exceeds 1,200 characters
         * @implNote Precondition: each field is non-blank and at most 1,200 characters. Postcondition: every field contains bounded text.
         */
        public Recommendation {
            requireText(possibleCause);
            requireText(nextCheck);
            requireText(evidenceQuote);
            requireText(uncertainty);
        }

        private static void requireText(String text) {
            if (text == null || text.isBlank() || text.length() > 1_200) {
                throw new IllegalArgumentException("Advice needs four non-blank, bounded text fields");
            }
        }
    }
}
