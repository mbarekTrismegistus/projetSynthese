package ma.enset.chatbot.config;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class OptionalOpenAiEnvironmentTest {
    @Test
    void disablesAiModelsOnlyWhenNoKeyIsConfigured() {
        var empty = new MockEnvironment().withProperty("OPENAI_API_KEY", "");
        new OptionalOpenAiEnvironment().postProcessEnvironment(empty, null);
        assertEquals("none", empty.getProperty("spring.ai.model.chat"));
        assertEquals("none", empty.getProperty("spring.ai.model.embedding"));

        var configured = new MockEnvironment().withProperty("OPENAI_API_KEY", "demo-key");
        new OptionalOpenAiEnvironment().postProcessEnvironment(configured, null);
        assertNull(configured.getProperty("spring.ai.model.chat"));
    }
}
