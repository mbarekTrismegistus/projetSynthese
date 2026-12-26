package ma.enset.chatbot.config;

import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class ServiceTokenProvider {
    private final RestClient client = RestClient.create();
    private final String tokenUrl;
    private final String clientId;
    private final String secret;
    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public ServiceTokenProvider(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${ebank.internal.client-id}") String clientId,
            @Value("${ebank.internal.client-secret}") String secret) {
        this.tokenUrl = issuer + "/protocol/openid-connect/token";
        this.clientId = clientId;
        this.secret = secret;
    }

    public synchronized String token() {
        if (token != null && Instant.now().isBefore(expiresAt)) return token;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", secret);
        Map<?, ?> response = client.post().uri(tokenUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Map.class);
        if (response == null || !(response.get("access_token") instanceof String value)) {
            throw new IllegalStateException("Could not obtain an internal service token");
        }
        token = value;
        Object lifetime = response.get("expires_in");
        int seconds = lifetime instanceof Number number ? number.intValue() : 60;
        expiresAt = Instant.now().plusSeconds(Math.max(1, seconds - 30));
        return token;
    }
}
