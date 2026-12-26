package ma.enset.notification;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ma.enset.notification.domain.CreditNotificationRepository;
import ma.enset.notification.events.CreditEventListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
@AutoConfigureMockMvc
class NotificationApiTest {

    @Autowired CreditEventListener listener;
    @Autowired CreditNotificationRepository repository;
    @Autowired MockMvc mvc;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void replayedDecisionCreatesOneNotificationVisibleOnlyToItsClient() throws Exception {
        String submitted = """
                {"eventId":"event-created","reference":"CR-1","customerSubject":"client-a",
                 "type":"SUBMITTED","status":"PENDING","occurredAt":"2026-12-26T10:00:00Z"}
                """;
        String decided = """
                {"eventId":"event-decided","reference":"CR-1","customerSubject":"client-a",
                 "type":"DECIDED","status":"REJECTED","decisionReason":"Insufficient income",
                 "decidedAt":"2026-12-26T11:00:00Z","occurredAt":"2026-12-26T11:00:00Z",
                 "amount":2500.00,"durationMonths":12,"channel":"ANGULAR","submittedAt":"2026-12-26T10:00:00Z"}
                """;
        listener.onEvent(submitted);
        listener.onEvent(decided);
        listener.onEvent(decided);
        org.junit.jupiter.api.Assertions.assertEquals(1, repository.count());

        mvc.perform(get("/notifications/mine").with(client("client-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value("event-decided"))
                .andExpect(jsonPath("$[0].reference").value("CR-1"))
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
        mvc.perform(get("/notifications/mine").with(client("client-b")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/notifications/mine").with(advisor()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notifications/mine"))
                .andExpect(status().isUnauthorized());
    }

    private JwtRequestPostProcessor client(String subject) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));
    }

    private JwtRequestPostProcessor advisor() {
        return jwt().jwt(token -> token.subject("advisor"))
                .authorities(new SimpleGrantedAuthority("ROLE_CONSEILLER"));
    }
}
