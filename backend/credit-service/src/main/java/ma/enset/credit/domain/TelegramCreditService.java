package ma.enset.credit.domain;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TelegramCreditService {
    private final TelegramLinkRepository links;
    private final CreditRequestService credits;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TelegramCreditService(TelegramLinkRepository links, CreditRequestService credits, Clock clock) {
        this.links = links;
        this.credits = credits;
        this.clock = clock;
    }

    @Transactional
    public LinkCode issue(String subject) {
        if (subject == null || subject.isBlank()) throw new IllegalArgumentException("Login required");
        byte[] bytes = new byte[18];
        random.nextBytes(bytes);
        String code = HexFormat.of().formatHex(bytes);
        TelegramLink link = links.findById(subject).orElseGet(() -> new TelegramLink(subject));
        Instant expiry = clock.instant().plusSeconds(600);
        link.issue(hash(code), expiry);
        links.save(link);
        return new LinkCode(code, expiry, link.getChatId() != null);
    }

    @Transactional(readOnly = true)
    public boolean linked(String subject) {
        return links.findById(subject).map(link -> link.getChatId() != null).orElse(false);
    }

    @Transactional
    public String redeem(long chatId, String code) {
        if (chatId <= 0 || code == null || !code.matches("[0-9a-f]{36}")) {
            throw new IllegalArgumentException("Invalid link code");
        }
        TelegramLink link = links.findByCodeHash(hash(code))
                .orElseThrow(() -> new IllegalArgumentException("Invalid link code"));
        if (links.findByChatId(chatId).filter(existing -> !existing.getCustomerSubject().equals(link.getCustomerSubject())).isPresent()) {
            throw new IllegalStateException("This Telegram chat is already linked to another client");
        }
        link.redeem(chatId, clock.instant());
        links.save(link);
        return "Telegram linked to your eBank account.";
    }

    @Transactional
    public CreditRequest submit(long chatId, BigDecimal amount, int durationMonths, String requestId) {
        return credits.submitTelegram(subjectFor(chatId), amount, durationMonths, requestId);
    }

    @Transactional(readOnly = true)
    public CreditRequest status(long chatId, String reference) {
        String subject = subjectFor(chatId);
        CreditRequest request = credits.get(reference);
        if (!request.getCustomerSubject().equals(subject)) {
            throw new NoSuchElementException("Credit request not found: " + reference);
        }
        return request;
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> mine(long chatId) {
        return credits.mine(subjectFor(chatId));
    }

    private String subjectFor(long chatId) {
        return links.findByChatId(chatId).map(TelegramLink::getCustomerSubject)
                .orElseThrow(() -> new IllegalArgumentException("Link Telegram from your eBank account first"));
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    public record LinkCode(String code, Instant expiresAt, boolean alreadyLinked) {}
}
