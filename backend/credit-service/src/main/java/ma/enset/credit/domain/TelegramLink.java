package ma.enset.credit.domain;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class TelegramLink {
    @Id
    @Column(length = 100)
    private String customerSubject;

    @Column(unique = true)
    private Long chatId;

    @Column(length = 64)
    private String codeHash;

    private Instant expiresAt;

    protected TelegramLink() {}

    public TelegramLink(String customerSubject) {
        this.customerSubject = customerSubject;
    }

    public void issue(String codeHash, Instant expiresAt) {
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    public void redeem(long chatId, Instant now) {
        if (codeHash == null || expiresAt == null || !expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Link code expired");
        }
        this.chatId = chatId;
        this.codeHash = null;
        this.expiresAt = null;
    }

    public String getCustomerSubject() { return customerSubject; }
    public Long getChatId() { return chatId; }
    public String getCodeHash() { return codeHash; }
    public Instant getExpiresAt() { return expiresAt; }
}
