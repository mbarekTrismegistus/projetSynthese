package ma.enset.chatbot.agent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import java.util.Arrays;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class EBankAgent {

    private final ChatClient chatClient;

    public EBankAgent(ChatClient.Builder builder, ToolCallbackProvider mcpTools) {
        Set<String> creditTools = Set.of("linkTelegram", "submitTelegramCredit", "telegramCreditStatus", "telegramMyCredits");
        var safeTools = Arrays.stream(mcpTools.getToolCallbacks())
                .filter(tool -> !creditTools.contains(tool.getToolDefinition().name())).toArray(org.springframework.ai.tool.ToolCallback[]::new);
        this.chatClient = builder.defaultSystem("You are the eBank assistant. Use customer and bank account tools to answer accurately. Ask for missing identifiers and never invent account data.")
                .defaultToolCallbacks(safeTools).build();
    }

    public String chat(String query) {
        return chatClient.prompt().user(query).call().content();
    }
}
