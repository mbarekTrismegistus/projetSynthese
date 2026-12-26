package ma.enset.credit.domain;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.enset.credit.events.CreditEvent;
import ma.enset.credit.events.OutboxEvent;
import ma.enset.credit.events.OutboxEventRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class CreditRequestService {

    private final CreditRequestRepository repository;
    private final Clock clock;
    private final OutboxEventRepository outbox;
    private final ObjectMapper mapper;

    public CreditRequestService(CreditRequestRepository repository, Clock clock, OutboxEventRepository outbox,
            ObjectMapper mapper) {
        this.repository = repository;
        this.clock = clock;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    @Transactional
    public CreditRequest submit(String customerSubject, BigDecimal amount, int durationMonths,
            SubmissionChannel channel) {
        CreditRequest request = CreditRequest.submit(customerSubject, amount, durationMonths, channel, clock.instant());
        repository.saveAndFlush(request);
        outbox.save(OutboxEvent.from(request, CreditEvent.EventType.SUBMITTED, clock.instant(), mapper));
        return request;
    }

    @Transactional
    public CreditRequest submitTelegram(String customerSubject, BigDecimal amount, int durationMonths, String requestId) {
        if (requestId == null || !requestId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            throw new IllegalArgumentException("A valid Telegram request ID is required");
        }
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.precision() > 19
                || durationMonths < 1 || durationMonths > 360) {
            throw new IllegalArgumentException("Invalid credit amount or duration");
        }
        var existing = repository.findByTelegramRequestId(requestId);
        if (existing.isPresent()) {
            CreditRequest request = existing.get();
            if (!request.getCustomerSubject().equals(customerSubject)
                    || request.getAmount().compareTo(amount) != 0 || request.getDurationMonths() != durationMonths) {
                throw new IllegalStateException("Telegram request ID already used");
            }
            return request;
        }
        CreditRequest request = CreditRequest.submit(customerSubject, amount, durationMonths, SubmissionChannel.TELEGRAM, clock.instant());
        request.setTelegramRequestId(requestId);
        repository.saveAndFlush(request);
        outbox.save(OutboxEvent.from(request, CreditEvent.EventType.SUBMITTED, clock.instant(), mapper));
        return request;
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> mine(String customerSubject) {
        return repository.findByCustomerSubjectOrderBySubmittedAtDesc(customerSubject);
    }

    @Transactional(readOnly = true)
    public CreditRequest get(String reference) {
        return repository.findById(reference)
                .orElseThrow(() -> new NoSuchElementException("Credit request not found: " + reference));
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> list(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("from must be on or before to");
        }
        Instant start = from == null ? null : from.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Specification<CreditRequest> filter = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (start != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("submittedAt"), start));
            }
            if (end != null) {
                predicates.add(builder.lessThan(root.get("submittedAt"), end));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return repository.findAll(filter, Sort.by(Sort.Direction.DESC, "submittedAt"));
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(LocalDate from, LocalDate to) {
        List<CreditRequest> requests = list(from, to);
        long pending = requests.stream().filter(request -> request.getStatus() == CreditStatus.PENDING).count();
        long accepted = requests.stream().filter(request -> request.getStatus() == CreditStatus.ACCEPTED).count();
        long rejected = requests.stream().filter(request -> request.getStatus() == CreditStatus.REJECTED).count();
        long decisionSeconds = requests.stream().filter(request -> request.getDecidedAt() != null)
                .mapToLong(request -> Duration.between(request.getSubmittedAt(), request.getDecidedAt()).toSeconds())
                .sum();
        long treated = accepted + rejected;
        return new Dashboard(pending, accepted, rejected, treated == 0 ? null : decisionSeconds / treated);
    }

    @Transactional
    public CreditRequest decide(String reference, CreditStatus decision, String reason) {
        CreditRequest request = get(reference);
        request.decide(decision, reason, clock.instant());
        repository.saveAndFlush(request);
        outbox.save(OutboxEvent.from(request, CreditEvent.EventType.DECIDED, clock.instant(), mapper));
        return request;
    }

    public record Dashboard(long pending, long accepted, long rejected, Long averageDecisionDelaySeconds) {
    }
}
