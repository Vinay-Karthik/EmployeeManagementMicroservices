package org.example.attendance.config;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.attendance.client.KeycloakTokenFeignClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Fetches fresh Keycloak client-credentials access tokens for internal service Feign calls.
 */
@Component
public class InternalServiceTokenProvider {

    private final ObjectProvider<KeycloakTokenFeignClient> tokenClientProvider;
    private final boolean enabled;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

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
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        JsonNode response = tokenClientProvider.getObject().fetchToken(realm, form);
        if (response == null || !response.hasNonNull("access_token")) {
            throw new IllegalStateException("Failed to obtain internal service token from Keycloak");
        }
        return response.get("access_token").asText();
    }
}
