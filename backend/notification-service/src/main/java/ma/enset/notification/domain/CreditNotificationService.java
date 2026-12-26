package ma.enset.notification.domain;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.enset.notification.events.CreditEvent;

@Service
public class CreditNotificationService {

    private final CreditNotificationRepository repository;
    private final Clock clock;

    public CreditNotificationService(CreditNotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void receive(CreditEvent event) {
        if (!"DECIDED".equals(event.type())) {
            return;
        }
        if (event.eventId() == null || event.reference() == null || event.customerSubject() == null
                || event.decisionReason() == null || event.decidedAt() == null
                || (!"ACCEPTED".equals(event.status()) && !"REJECTED".equals(event.status()))) {
            throw new IllegalArgumentException("Invalid credit decision event");
        }
        if (!repository.existsById(event.eventId())) {
            repository.saveAndFlush(new CreditNotification(event, clock.instant()));
        }
    }

    @Transactional(readOnly = true)
    public List<CreditNotification> mine(String customerSubject) {
        return repository.findByCustomerSubjectOrderByCreatedAtDesc(customerSubject);
    }
}
