package ma.enset.credit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.NoSuchElementException;
import ma.enset.credit.domain.CreditRequest;
import ma.enset.credit.domain.SubmissionChannel;
import ma.enset.credit.domain.TelegramCreditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:telegram-test;DB_CLOSE_DELAY=-1",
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
class TelegramCreditTest {
    @Autowired MockMvc mvc;
    @Autowired TelegramCreditService telegram;

    @Test
    void linkingAndOwnershipAreVerifiedByTheCreditService() throws Exception {
        mvc.perform(post("/telegram-link")).andExpect(status().isUnauthorized());
        mvc.perform(post("/telegram-link").with(jwt().jwt(token -> token.subject("advisor"))
                .authorities(new SimpleGrantedAuthority("ROLE_CONSEILLER"))))
                .andExpect(status().isForbidden());

        var code = telegram.issue("client-a");
        assertFalse(code.alreadyLinked());
        assertThrows(IllegalArgumentException.class, () -> telegram.redeem(123L, "wrong"));
        assertEquals("Telegram linked to your eBank account.", telegram.redeem(123L, code.code()));
        assertThrows(IllegalArgumentException.class, () -> telegram.redeem(123L, code.code()));
        assertThrows(IllegalArgumentException.class,
                () -> telegram.submit(456L, new BigDecimal("1000"), 12, "26d632ed-431e-470e-b2aa-4e86a70cb79a"));
        assertThrows(IllegalStateException.class,
                () -> telegram.redeem(123L, telegram.issue("client-b").code()));

        String requestId = "59bd8be1-2e1b-4137-bf59-a0cf209fd9af";
        CreditRequest request = telegram.submit(123L, new BigDecimal("2500.00"), 12, requestId);
        assertEquals(request.getReference(), telegram.submit(123L, new BigDecimal("2500.00"), 12, requestId).getReference());
        assertThrows(IllegalStateException.class,
                () -> telegram.submit(123L, new BigDecimal("2501.00"), 12, requestId));
        assertThrows(IllegalArgumentException.class, () -> telegram.submit(123L, null, 12, requestId));
        assertEquals("client-a", request.getCustomerSubject());
        assertEquals(SubmissionChannel.TELEGRAM, request.getChannel());
        assertEquals(request.getReference(), telegram.status(123L, request.getReference()).getReference());
        telegram.redeem(456L, telegram.issue("client-b").code());
        assertThrows(NoSuchElementException.class, () -> telegram.status(456L, request.getReference()));

        mvc.perform(get("/credit-requests/mine").with(jwt().jwt(token -> token.subject("client-a"))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value(request.getReference()))
                .andExpect(jsonPath("$[0].channel").value("TELEGRAM"));
        mvc.perform(get("/credit-requests/mine").with(jwt().jwt(token -> token.subject("client-b"))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(jsonPath("$.length()").value(0));
    }
}
