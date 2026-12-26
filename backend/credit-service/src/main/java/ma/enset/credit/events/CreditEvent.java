package ma.enset.credit.events;

import java.math.BigDecimal;
import java.time.Instant;

import ma.enset.credit.domain.CreditStatus;
import ma.enset.credit.domain.SubmissionChannel;

public record CreditEvent(String eventId, String reference, String customerSubject, EventType type,
        BigDecimal amount, int durationMonths, SubmissionChannel channel, CreditStatus status,
        String decisionReason, Instant submittedAt, Instant decidedAt, Instant occurredAt) {

    public enum EventType { SUBMITTED, DECIDED }
}
