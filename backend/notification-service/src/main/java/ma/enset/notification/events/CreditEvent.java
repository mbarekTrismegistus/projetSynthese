package ma.enset.notification.events;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreditEvent(String eventId, String reference, String customerSubject, String type,
        String status, String decisionReason, Instant decidedAt, Instant occurredAt) {
}
