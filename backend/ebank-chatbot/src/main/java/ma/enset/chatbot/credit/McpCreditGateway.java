package ma.enset.chatbot.credit;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

@Service
public class McpCreditGateway {
    private final McpSyncClient client;
    private final ObjectMapper json;

    public McpCreditGateway(List<McpSyncClient> clients, ObjectMapper json) {
        this.client = clients.stream().filter(candidate -> "credit-service".equals(candidate.getServerInfo().name()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Credit MCP server is unavailable"));
        this.json = json;
    }

    public String link(long chatId, String code) {
        JsonNode result = parse(call("linkTelegram", Map.of("chatId", chatId, "code", code)));
        return result.isTextual() ? result.asText() : result.toString();
    }

    public JsonNode submit(long chatId, BigDecimal amount, int months, String requestId) {
        return parse(call("submitTelegramCredit", Map.of("chatId", chatId, "amount", amount,
                "durationMonths", months, "requestId", requestId)));
    }

    public JsonNode status(long chatId, String reference) {
        return parse(call("telegramCreditStatus", Map.of("chatId", chatId, "reference", reference)));
    }

    public JsonNode mine(long chatId) {
        return parse(call("telegramMyCredits", Map.of("chatId", chatId)));
    }

    private String call(String tool, Map<String, Object> args) {
        CallToolResult result = client.callTool(new CallToolRequest(tool, args));
        String response = result.content().stream().filter(TextContent.class::isInstance)
                .map(TextContent.class::cast).map(TextContent::text).findFirst().orElse("");
        if (Boolean.TRUE.equals(result.isError())) {
            throw new IllegalArgumentException(response.isBlank() ? "Credit tool failed" : response);
        }
        return response;
    }

    private JsonNode parse(String text) {
        try {
            return json.readTree(text);
        } catch (Exception error) {
            throw new IllegalStateException("Credit tool returned an invalid response", error);
        }
    }
}
