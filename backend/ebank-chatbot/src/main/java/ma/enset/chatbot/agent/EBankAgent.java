package ma.enset.chatbot.agent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import java.util.Arrays;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Service
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai", matchIfMissing = true)
public class EBankAgent {

    private final ChatClient chatClient;

    public EBankAgent(ChatClient.Builder builder, ToolCallbackProvider mcpTools) {
        Set<String> counselorTools = Set.of("getAllCustomers", "findCustomerById", "saveCustomer",
                "getAllBankAccounts", "getBankAccountById", "getAccountsByCustomerId", "saveBankAccount");
        var safeTools = Arrays.stream(mcpTools.getToolCallbacks())
                .filter(tool -> counselorTools.stream().anyMatch(name -> tool.getToolDefinition().name().equals(name)
                        || tool.getToolDefinition().name().endsWith("_" + name)))
                .toArray(org.springframework.ai.tool.ToolCallback[]::new);
        this.chatClient = builder.defaultSystem("You are the eBank assistant. Use customer and bank account tools to answer accurately. Ask for missing identifiers and never invent account data.")
                .defaultToolCallbacks(safeTools).build();
    }

    public String chat(String query) {
        return chatClient.prompt().user(query).call().content();
    }
}
