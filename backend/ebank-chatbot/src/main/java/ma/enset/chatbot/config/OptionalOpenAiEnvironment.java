package ma.enset.chatbot.config;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

/** Keep the Telegram credit workflow available when the optional AI assistant has no API key. */
public class OptionalOpenAiEnvironment implements EnvironmentPostProcessor {
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (StringUtils.hasText(environment.getProperty("OPENAI_API_KEY"))) return;
        environment.getPropertySources().addFirst(new MapPropertySource("ebank-no-openai-key", Map.of(
                "spring.ai.model.chat", "none",
                "spring.ai.model.embedding", "none",
                "spring.ai.model.image", "none",
                "spring.ai.model.audio.speech", "none",
                "spring.ai.model.audio.transcription", "none",
                "spring.ai.model.moderation", "none"
        )));
    }
}
