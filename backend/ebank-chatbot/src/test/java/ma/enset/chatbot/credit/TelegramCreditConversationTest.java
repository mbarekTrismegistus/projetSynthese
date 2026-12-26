package ma.enset.chatbot.credit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class TelegramCreditConversationTest {
    private final McpCreditGateway gateway = mock(McpCreditGateway.class);
    private final TelegramCreditConversation conversation = new TelegramCreditConversation(gateway);
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void interruptedAndUnconfirmedDraftsNeverCallTheSubmitTool() throws Exception {
        when(gateway.mine(10L)).thenReturn(json.readTree("[]"));
        conversation.handle(10L, "/credit");
        conversation.handle(10L, "2500.00");
        assertTrue(conversation.handle(10L, "12").contains("Nothing is saved yet"));
        assertTrue(conversation.handle(10L, "maybe").contains("Nothing is saved yet"));
        verify(gateway, never()).submit(anyLong(), any(), anyInt(), anyString());
        conversation.handle(10L, "/cancel");
        assertTrue(conversation.handle(10L, "CONFIRM").contains("/credit"));
        verify(gateway, never()).submit(anyLong(), any(), anyInt(), anyString());
    }

    @Test
    void confirmationCallsTheCreditToolOnceAndKeepsTheRetryId() throws Exception {
        when(gateway.mine(10L)).thenReturn(json.readTree("[]"));
        when(gateway.submit(eq(10L), eq(new BigDecimal("2500.00")), eq(12), anyString()))
                .thenThrow(new IllegalStateException("temporary outage"))
                .thenReturn(json.readTree("{\"reference\":\"CR-demo\",\"status\":\"PENDING\",\"amount\":2500,\"durationMonths\":12}"));
        conversation.handle(10L, "/credit");
        conversation.handle(10L, "2500.00");
        conversation.handle(10L, "12");
        assertThrows(IllegalStateException.class, () -> conversation.handle(10L, "CONFIRM"));
        assertTrue(conversation.handle(10L, "CONFIRM").contains("CR-demo"));
        var ids = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(gateway, times(2)).submit(eq(10L), eq(new BigDecimal("2500.00")), eq(12), ids.capture());
        assertEquals(ids.getAllValues().get(0), ids.getAllValues().get(1));
    }
}
