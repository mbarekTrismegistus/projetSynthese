package ma.enset.notification.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import ma.enset.notification.events.CreditEvent;

@Entity
public class CreditNotification {

    @Id
    @Column(length = 36)
    private String eventId;

    @Column(nullable = false, length = 40)
    private String reference;

    @Column(nullable = false, length = 100)
    private String customerSubject;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, length = 1000)
    private String decisionReason;

    @Column(nullable = false)
    private Instant decidedAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected CreditNotification() {
    }

    public CreditNotification(CreditEvent event, Instant createdAt) {
        this.eventId = event.eventId();
        this.reference = event.reference();
        this.customerSubject = event.customerSubject();
        this.status = event.status();
        this.decisionReason = event.decisionReason();
        this.decidedAt = event.decidedAt();
        this.createdAt = createdAt;
    }

    public String getEventId() { return eventId; }
    public String getReference() { return reference; }
    public String getCustomerSubject() { return customerSubject; }
    public String getStatus() { return status; }
    public String getDecisionReason() { return decisionReason; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
