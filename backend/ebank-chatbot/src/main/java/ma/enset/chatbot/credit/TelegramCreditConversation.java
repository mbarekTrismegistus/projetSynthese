package ma.enset.chatbot.credit;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;

@Service
public class TelegramCreditConversation {
    private final McpCreditGateway gateway;
    private final Map<Long, Draft> drafts = new ConcurrentHashMap<>();

    public TelegramCreditConversation(McpCreditGateway gateway) { this.gateway = gateway; }

    public String handle(long chatId, String message) {
        String text = message == null ? "" : message.trim();
        if (text.startsWith("/link ")) {
            String code = text.substring(6).trim();
            if (!code.matches("[0-9a-f]{36}")) return "Invalid link code. Generate a new code in My credit applications.";
            return gateway.link(chatId, code);
        }
        if (text.equalsIgnoreCase("/credit")) {
            gateway.mine(chatId); // Require a verified account before collecting a draft.
            drafts.put(chatId, new Draft());
            return "Credit request started. Enter the amount (for example 2500.00). Use /cancel to stop.";
        }
        if (text.equalsIgnoreCase("/cancel")) {
            drafts.remove(chatId);
            return "Draft cancelled. No credit request was submitted.";
        }
        if (text.startsWith("/status ")) {
            JsonNode request = gateway.status(chatId, text.substring(8).trim());
            return summary(request);
        }
        if (text.equalsIgnoreCase("/mine")) {
            JsonNode requests = gateway.mine(chatId);
            if (!requests.isArray() || requests.isEmpty()) return "You have no credit requests yet.";
            StringBuilder response = new StringBuilder("Your credit requests:\n");
            requests.forEach(request -> response.append(summary(request)).append('\n'));
            return response.toString().trim();
        }
        Draft draft = drafts.get(chatId);
        if (draft == null) return "Use /link CODE, /credit, /mine or /status REFERENCE.";
        if (draft.stage == Stage.AMOUNT) {
            try {
                BigDecimal amount = new BigDecimal(text);
                if (amount.signum() <= 0 || amount.scale() > 2 || amount.precision() > 19) throw new NumberFormatException();
                draft.amount = amount;
                draft.stage = Stage.DURATION;
                return "Enter the duration in months (1 to 360).";
            } catch (NumberFormatException error) {
                return "Enter a positive amount with at most two decimal places.";
            }
        }
        if (draft.stage == Stage.DURATION) {
            try {
                int months = Integer.parseInt(text);
                if (months < 1 || months > 360) throw new NumberFormatException();
                draft.months = months;
                draft.stage = Stage.CONFIRM;
                return "Review: " + draft.amount.toPlainString() + " over " + months
                        + " months. Reply CONFIRM to submit, or /cancel. Nothing is saved yet.";
            } catch (NumberFormatException error) {
                return "Enter a whole number of months between 1 and 360.";
            }
        }
        if (!text.equalsIgnoreCase("confirm")) return "Reply CONFIRM to submit, or /cancel. Nothing is saved yet.";
        JsonNode submitted = gateway.submit(chatId, draft.amount, draft.months, draft.requestId);
        drafts.remove(chatId);
        return "Credit request submitted. " + summary(submitted);
    }

    private static String summary(JsonNode request) {
        return request.path("reference").asText() + " — " + request.path("status").asText()
                + " (" + request.path("amount").asText() + ", " + request.path("durationMonths").asText()
                + " months)";
    }

    private enum Stage { AMOUNT, DURATION, CONFIRM }

    private static class Draft {
        Stage stage = Stage.AMOUNT;
        BigDecimal amount;
        int months;
        String requestId = UUID.randomUUID().toString();
    }
}
