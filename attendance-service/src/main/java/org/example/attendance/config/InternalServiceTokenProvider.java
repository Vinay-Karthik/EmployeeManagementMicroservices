package org.example.attendance.config;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.attendance.client.KeycloakTokenFeignClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.Instant;

/**
 * Fetches and caches Keycloak client-credentials access tokens for internal service Feign calls.
 */
@Component
public class InternalServiceTokenProvider {

    private final ObjectProvider<KeycloakTokenFeignClient> tokenClientProvider;
    private final boolean enabled;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    private volatile String cachedToken;
    private volatile Instant expiresAt = Instant.EPOCH;

    public InternalServiceTokenProvider(
            ObjectProvider<KeycloakTokenFeignClient> tokenClientProvider,
            @Value("${keycloak.internal-auth.enabled:true}") boolean enabled,
            @Value("${keycloak.realm:employee-management}") String realm,
            @Value("${keycloak.internal-auth.client-id:ems-internal-service}") String clientId,
            @Value("${keycloak.internal-auth.client-secret:ems-internal-service-secret}") String clientSecret) {
        this.tokenClientProvider = tokenClientProvider;
        this.enabled = enabled;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getAccessToken() {
        String token = cachedToken;
        if (token != null && Instant.now().isBefore(expiresAt.minusSeconds(30))) {
            return token;
        }
        synchronized (this) {
            if (cachedToken != null && Instant.now().isBefore(expiresAt.minusSeconds(30))) {
                return cachedToken;
            }
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);

            JsonNode response = tokenClientProvider.getObject().fetchToken(realm, form);
            if (response == null || !response.hasNonNull("access_token")) {
                throw new IllegalStateException("Failed to obtain internal service token from Keycloak");
            }
            long expiresIn = response.path("expires_in").asLong(300);
            cachedToken = response.get("access_token").asText();
            expiresAt = Instant.now().plusSeconds(Math.max(expiresIn, 60));
            return cachedToken;
        }
    }
}
