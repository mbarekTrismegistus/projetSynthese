package ma.enset.credit;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.enset.credit.domain.CreditRequestRepository;
import ma.enset.credit.events.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:credit-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.kafka.admin.auto-create=false",
        "credit.outbox.publisher.enabled=false"
})
@AutoConfigureMockMvc
class CreditRequestApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CreditRequestRepository repository;
    @Autowired OutboxEventRepository outbox;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
        outbox.deleteAll();
    }

    @Test
    void clientOwnershipAndCounselorAccessAreEnforcedByTheApi() throws Exception {
        mvc.perform(post("/credit-requests").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":2500,\"durationMonths\":12}"))
                .andExpect(status().isUnauthorized());

        String reference = submitAs("client-a");
        mvc.perform(get("/credit-requests/mine").with(client("client-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value(reference))
                .andExpect(jsonPath("$[0].customerSubject").value("client-a"));
        mvc.perform(get("/credit-requests/mine").with(client("client-b")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/credit-requests/" + reference).with(client("client-b")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/credit-requests/dashboard").with(client("client-a")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/credit-requests/" + reference + "/decision").with(client("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"ACCEPTED\",\"reason\":\"Approved\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/credit-requests").with(counselor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":1000,\"durationMonths\":6}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/credit-requests").with(counselor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value(reference));
        org.junit.jupiter.api.Assertions.assertEquals(1, outbox.count());
    }

    @Test
    void decisionIsFinalAndDashboardFiltersBySubmissionDate() throws Exception {
        String reference = submitAs("client-a");
        mvc.perform(post("/credit-requests/" + reference + "/decision").with(counselor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"ACCEPTED\",\"reason\":\"  Meets criteria  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.decisionReason").value("Meets criteria"));
        mvc.perform(post("/credit-requests/" + reference + "/decision").with(counselor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECTED\",\"reason\":\"Changed mind\"}"))
                .andExpect(status().isConflict());
        String secondReference = submitAs("client-b");
        mvc.perform(post("/credit-requests/" + secondReference + "/decision").with(counselor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECTED\",\"reason\":\"Insufficient income\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get("/credit-requests/dashboard").with(counselor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(0))
                .andExpect(jsonPath("$.accepted").value(1))
                .andExpect(jsonPath("$.rejected").value(1))
                .andExpect(jsonPath("$.averageDecisionDelaySeconds").isNumber());
        org.junit.jupiter.api.Assertions.assertEquals(4, outbox.count());
        org.junit.jupiter.api.Assertions.assertEquals(4,
                outbox.findAll().stream().map(event -> event.getEventId()).distinct().count());
        String tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1).toString();
        mvc.perform(get("/credit-requests/dashboard").with(counselor()).param("from", tomorrow))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(0));
        mvc.perform(get("/credit-requests/dashboard").with(counselor())
                .param("from", tomorrow).param("to", LocalDate.now(ZoneOffset.UTC).toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidSubmissionAndDecisionDoNotChangeStoredData() throws Exception {
        mvc.perform(post("/credit-requests").with(client("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":0,\"durationMonths\":0}"))
                .andExpect(status().isBadRequest());
        String reference = submitAs("client-a");
        mvc.perform(post("/credit-requests/" + reference + "/decision").with(counselor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECTED\",\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/credit-requests/" + reference).with(counselor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(get("/credit-requests/dashboard").with(counselor()))
                .andExpect(jsonPath("$.pending").value(1));
    }

    private String submitAs(String subject) throws Exception {
        String response = mvc.perform(post("/credit-requests").with(client(subject))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":2500,\"durationMonths\":12,\"customerSubject\":\"forged\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        JsonNode body = json.readTree(response);
        return body.get("reference").asText();
    }

    private JwtRequestPostProcessor client(String subject) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));
    }

    private JwtRequestPostProcessor counselor() {
        return jwt().jwt(token -> token.subject("advisor"))
                .authorities(new SimpleGrantedAuthority("ROLE_CONSEILLER"));
    }
}
