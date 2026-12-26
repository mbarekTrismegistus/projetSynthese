package ma.enset.credit.events;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import ma.enset.credit.domain.CreditRequest;

@Entity
public class OutboxEvent {

    @Id
    @Column(length = 36)
    private String eventId;

    @Column(nullable = false, length = 40)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CreditEvent.EventType type;

    @Column(nullable = false, length = 4000)
    private String payload;

    @Column(nullable = false)
    private Instant occurredAt;

    private Instant publishedAt;

    @Version
    private Long version;

    protected OutboxEvent() {
    }

    public static OutboxEvent from(CreditRequest request, CreditEvent.EventType type, Instant occurredAt,
            com.fasterxml.jackson.databind.ObjectMapper mapper) {
        OutboxEvent outbox = new OutboxEvent();
        outbox.eventId = UUID.randomUUID().toString();
        outbox.reference = request.getReference();
        outbox.type = type;
        outbox.occurredAt = occurredAt;
        CreditEvent event = new CreditEvent(outbox.eventId, request.getReference(), request.getCustomerSubject(),
                type, request.getAmount(), request.getDurationMonths(), request.getChannel(), request.getStatus(),
                request.getDecisionReason(), request.getSubmittedAt(), request.getDecidedAt(), occurredAt);
        try {
            outbox.payload = mapper.writeValueAsString(event);
        } catch (com.fasterxml.jackson.core.JsonProcessingException error) {
            throw new IllegalStateException("Cannot serialize credit event", error);
        }
        return outbox;
    }

    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public String getEventId() { return eventId; }
    public String getReference() { return reference; }
    public CreditEvent.EventType getType() { return type; }
    public String getPayload() { return payload; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getPublishedAt() { return publishedAt; }
}
