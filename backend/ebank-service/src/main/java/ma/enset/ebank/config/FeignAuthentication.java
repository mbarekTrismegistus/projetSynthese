package ma.enset.ebank.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignAuthentication {
    @Bean
    RequestInterceptor serviceBearerToken(ServiceTokenProvider tokens) {
        return template -> template.header("Authorization", "Bearer " + tokens.token());
    }
}
