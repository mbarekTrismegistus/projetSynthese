package ma.enset.credit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.enset.credit.domain.CreditRequest;
import ma.enset.credit.domain.SubmissionChannel;
import ma.enset.credit.events.CreditEvent;
import ma.enset.credit.events.OutboxEvent;
import ma.enset.credit.events.OutboxEventRepository;
import ma.enset.credit.events.OutboxPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;

class OutboxPublisherTest {

    private final Instant time = Instant.parse("2026-12-26T10:00:00Z");
    private final Clock clock = Clock.fixed(time, ZoneOffset.UTC);

    @Test
    void usesCreditReferenceAsKafkaKeyAndMarksAcknowledgedEventPublished() {
        OutboxEvent event = newEvent();
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        KafkaTemplate<String, String> kafka = kafka();
        when(repository.findByPublishedAtIsNullOrderByOccurredAtAsc(any(Pageable.class)))
                .thenReturn(List.of(event));
        when(kafka.send("credit.events", event.getReference(), event.getPayload()))
                .thenReturn(CompletableFuture.completedFuture(null));

        new OutboxPublisher(repository, kafka, clock, "credit.events").publishPending();

        verify(kafka).send("credit.events", event.getReference(), event.getPayload());
        verify(repository).save(event);
        assertNotNull(event.getPublishedAt());
    }

    @Test
    void keepsEventPendingWhenKafkaRejectsIt() {
        OutboxEvent event = newEvent();
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        KafkaTemplate<String, String> kafka = kafka();
        when(repository.findByPublishedAtIsNullOrderByOccurredAtAsc(any(Pageable.class)))
                .thenReturn(List.of(event));
        when(kafka.send("credit.events", event.getReference(), event.getPayload()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));

        new OutboxPublisher(repository, kafka, clock, "credit.events").publishPending();

        assertNull(event.getPublishedAt());
        verify(repository).findByPublishedAtIsNullOrderByOccurredAtAsc(any(Pageable.class));
        verify(repository, never()).save(any());
    }

    private OutboxEvent newEvent() {
        CreditRequest request = CreditRequest.submit("client-a", new BigDecimal("2500.00"), 12,
                SubmissionChannel.ANGULAR, time);
        return OutboxEvent.from(request, CreditEvent.EventType.SUBMITTED, time,
                new ObjectMapper().findAndRegisterModules());
    }

    @SuppressWarnings("unchecked")
    private KafkaTemplate<String, String> kafka() {
        return mock(KafkaTemplate.class);
    }
}
