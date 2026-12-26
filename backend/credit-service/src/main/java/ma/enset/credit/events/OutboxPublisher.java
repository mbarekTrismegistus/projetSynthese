package ma.enset.credit.events;

import java.time.Clock;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "credit.outbox.publisher.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger LOG = Logger.getLogger(OutboxPublisher.class.getName());
    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private final String topic;

    public OutboxPublisher(OutboxEventRepository repository, KafkaTemplate<String, String> kafka, Clock clock,
            @Value("${credit.events.topic}") String topic) {
        this.repository = repository;
        this.kafka = kafka;
        this.clock = clock;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${credit.outbox.publish-delay-ms}")
    public void publishPending() {
        for (OutboxEvent event : repository.findByPublishedAtIsNullOrderByOccurredAtAsc(Pageable.ofSize(100))) {
            try {
                kafka.send(topic, event.getReference(), event.getPayload()).get(10, TimeUnit.SECONDS);
                event.markPublished(clock.instant());
                repository.save(event);
            } catch (Exception error) {
                LOG.log(Level.WARNING, "Credit event remains in outbox: " + event.getEventId(), error);
                break;
            }
        }
    }
}

@Configuration
class CreditTopicConfiguration {

    @Bean
    NewTopic creditEventsTopic(@Value("${credit.events.topic}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }
}
