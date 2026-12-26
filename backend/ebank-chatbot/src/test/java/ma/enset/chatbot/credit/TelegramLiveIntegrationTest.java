package ma.enset.chatbot.credit;

import static org.junit.jupiter.api.Assertions.*;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Runs against the local Docker stack only when explicitly enabled by the demo script. */
@EnabledIfEnvironmentVariable(named = "EBANK_LIVE_TEST", matches = "true")
@SpringBootTest(properties = {"server.port=0", "eureka.client.enabled=false", "spring.cloud.discovery.enabled=false"})
class TelegramLiveIntegrationTest {
    @Autowired TelegramCreditConversation conversation;

    @Test
    void confirmedTelegramConversationUsesCreditMcpAndInterruptedDraftDoesNotSubmit() {
        long chatId = Long.parseLong(System.getenv("EBANK_E2E_CHAT_ID"));
        String code = System.getenv("EBANK_E2E_LINK_CODE");
        assertEquals("Telegram linked to your eBank account.", conversation.handle(chatId, "/link " + code));
        assertTrue(conversation.handle(chatId, "/credit").contains("Enter the amount"));
        assertTrue(conversation.handle(chatId, "3700.00").contains("duration"));
        assertTrue(conversation.handle(chatId, "18").contains("Nothing is saved yet"));
        assertTrue(conversation.handle(chatId, "maybe").contains("Nothing is saved yet"));
        String before = conversation.handle(chatId, "/mine");
        assertFalse(before.contains("3700.00"));
        String submitted = conversation.handle(chatId, "CONFIRM");
        Matcher reference = Pattern.compile("CR-[0-9a-f-]{36}").matcher(submitted);
        assertTrue(reference.find(), submitted);
        String id = reference.group();
        assertTrue(conversation.handle(chatId, "/status " + id).contains("PENDING"));
        assertTrue(conversation.handle(chatId, "/mine").contains(id));
        conversation.handle(chatId, "/credit");
        conversation.handle(chatId, "9000.00");
        conversation.handle(chatId, "24");
        assertTrue(conversation.handle(chatId, "/cancel").contains("No credit request was submitted"));
        assertFalse(conversation.handle(chatId, "/mine").contains("9000.00"));
        System.out.println("TELEGRAM_REFERENCE=" + id);
    }
}
