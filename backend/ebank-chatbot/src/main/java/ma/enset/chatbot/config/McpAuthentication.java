package ma.enset.chatbot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;

@Configuration
public class McpAuthentication {
    @Bean
    McpSyncHttpClientRequestCustomizer mcpBearerToken(ServiceTokenProvider tokens) {
        return (builder, method, uri, body, context) -> builder.header("Authorization", "Bearer " + tokens.token());
    }
}
