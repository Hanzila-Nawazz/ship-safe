package edu.nust.seecs.shipsafe.advice;

import edu.nust.seecs.shipsafe.advice.AdviceProvider.Recommendation;
import edu.nust.seecs.shipsafe.advice.AdviceProvider.Request;
import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.core.Decision;
import edu.nust.seecs.shipsafe.core.FailureEvent;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/** Adds optional developer advice to an existing policy decision. */
public final class IncidentAdviser {
    static final int MAX_EVIDENCE_CHARS = 2_000;
    private static final int MAX_CONTEXT_CHARS = 512;

    private final AdviceProvider provider;

    /**
     * Creates an adviser with a configured provider.
     *
     * @param provider model provider for developer advice
     * @throws NullPointerException if provider is null
     * @implNote Precondition: provider is non-null. Postcondition: construction makes no provider request.
     */
    public IncidentAdviser(AdviceProvider provider) {
        this.provider = Objects.requireNonNull(provider, "provider");
    }

    /**
     * Requests one recommendation when the policy escalates a failure with evidence.
     *
     * @param event normalized failure with an already sanitized excerpt
     * @param decision authoritative policy decision for this event
     * @return the original decision, advice status, and optional recommendation
     * @throws NullPointerException if event or decision is null
     * @implNote Precondition: the event and policy message are safe to share with
     * the configured provider. Postcondition: the existing decision is preserved.
     */
    public Result advise(FailureEvent event, Decision decision) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(decision, "decision");
        if (!(decision.action() instanceof Action.Escalate escalation)) {
            return withoutAdvice(decision, Status.NOT_APPLICABLE);
        }
        String evidence = limit(event.evidence().strip(), MAX_EVIDENCE_CHARS);
        if (evidence.isBlank()) {
            return withoutAdvice(decision, Status.NO_EVIDENCE);
        }

        Request request = new Request(limit(event.jobId(), MAX_CONTEXT_CHARS),
                limit(event.kind(), MAX_CONTEXT_CHARS), limit(event.stage(), MAX_CONTEXT_CHARS),
                limit(escalation.message(), MAX_CONTEXT_CHARS), evidence);
        try {
            Recommendation proposed = provider.recommend(request);
            if (proposed == null || !evidence.contains(proposed.evidenceQuote())) {
                return withoutAdvice(decision, Status.UNGROUNDED);
            }
            return new Result(decision, Status.AVAILABLE, Optional.of(proposed));
        } catch (IOException | RuntimeException unavailable) {
            return withoutAdvice(decision, Status.PROVIDER_UNAVAILABLE);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return withoutAdvice(decision, Status.PROVIDER_UNAVAILABLE);
        }
    }

    private static String limit(String text, int length) {
        if (text.length() <= length) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(length - 1)) ? length - 1 : length;
        return text.substring(0, end);
    }

    private static Result withoutAdvice(Decision decision, Status status) {
        return new Result(decision, status, Optional.empty());
    }

    /** Outcome of the optional advice request. */
    public enum Status {
        /** A grounded recommendation was returned. */
        AVAILABLE,
        /** The decision does not request escalation. */
        NOT_APPLICABLE,
        /** No evidence is available for advice. */
        NO_EVIDENCE,
        /** Recommendation did not quote supplied evidence. */
        UNGROUNDED,
        /** Provider request failed or was interrupted. */
        PROVIDER_UNAVAILABLE
    }

    /**
     * The policy decision and any supplemental advice.
     *
     * @param decision original policy decision
     * @param status availability of the recommendation
     * @param recommendation developer-facing recommendation, when available
     */
    public record Result(Decision decision, Status status, Optional<Recommendation> recommendation) {
        /**
         * Checks that the availability status agrees with the result.
         *
         * @param decision original policy decision
         * @param status availability of the recommendation
         * @param recommendation developer-facing recommendation, when available
         * @throws NullPointerException if any result component is null
         * @throws IllegalArgumentException if advice is present for an unavailable status or vice versa
         * @implNote Precondition: all result fields are non-null and consistent. Postcondition: recommendation is present exactly when status is AVAILABLE.
         */
        public Result {
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(recommendation, "recommendation");
            if (recommendation.isPresent() != (status == Status.AVAILABLE)) {
                throw new IllegalArgumentException("Advice and status disagree");
            }
        }
    }
}
