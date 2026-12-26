package ma.enset.credit.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class CreditRequest {

    @Id
    @Column(length = 40)
    private String reference;

    @Column(nullable = false, length = 100)
    private String customerSubject;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    private int durationMonths;

    @Column(nullable = false)
    private Instant submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CreditStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubmissionChannel channel;

    @Column(length = 1000)
    private String decisionReason;

    private Instant decidedAt;

    @Column(unique = true, length = 36)
    private String telegramRequestId;

    @Version
    private Long version;

    protected CreditRequest() {
    }

    public static CreditRequest submit(String customerSubject, BigDecimal amount, int durationMonths,
            SubmissionChannel channel, Instant submittedAt) {
        if (customerSubject == null || customerSubject.isBlank() || channel == null || submittedAt == null) {
            throw new IllegalArgumentException("Verified customer, channel and time are required");
        }
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.precision() > 19) {
            throw new IllegalArgumentException("Amount must be positive with at most two decimal places");
        }
        if (durationMonths < 1 || durationMonths > 360) {
            throw new IllegalArgumentException("Duration must be between 1 and 360 months");
        }
        CreditRequest request = new CreditRequest();
        request.reference = "CR-" + UUID.randomUUID();
        request.customerSubject = customerSubject;
        request.amount = amount;
        request.durationMonths = durationMonths;
        request.channel = channel;
        request.submittedAt = submittedAt;
        request.status = CreditStatus.PENDING;
        return request;
    }

    public void decide(CreditStatus decision, String reason, Instant decidedAt) {
        if (decision != CreditStatus.ACCEPTED && decision != CreditStatus.REJECTED) {
            throw new IllegalArgumentException("Decision must be ACCEPTED or REJECTED");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000 || decidedAt == null) {
            throw new IllegalArgumentException("A decision reason and time are required");
        }
        if (status != CreditStatus.PENDING) {
            throw new IllegalStateException("This credit request already has a decision");
        }
        this.status = decision;
        this.decisionReason = reason.trim();
        this.decidedAt = decidedAt;
    }

    public String getReference() { return reference; }
    public String getCustomerSubject() { return customerSubject; }
    public BigDecimal getAmount() { return amount; }
    public int getDurationMonths() { return durationMonths; }
    public Instant getSubmittedAt() { return submittedAt; }
    public CreditStatus getStatus() { return status; }
    public SubmissionChannel getChannel() { return channel; }
    public String getDecisionReason() { return decisionReason; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getTelegramRequestId() { return telegramRequestId; }
    public void setTelegramRequestId(String telegramRequestId) { this.telegramRequestId = telegramRequestId; }
}
