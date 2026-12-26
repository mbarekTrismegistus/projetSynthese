package ma.enset.notification.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.enset.notification.domain.CreditNotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CreditEventListener {

    private final ObjectMapper mapper;
    private final CreditNotificationService service;

    public CreditEventListener(ObjectMapper mapper, CreditNotificationService service) {
        this.mapper = mapper;
        this.service = service;
    }

    @KafkaListener(topics = "${credit.events.topic}")
    public void onEvent(String payload) throws JsonProcessingException {
        service.receive(mapper.readValue(payload, CreditEvent.class));
    }
}
