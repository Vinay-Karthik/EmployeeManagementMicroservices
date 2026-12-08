package org.example.employee.client;

import lombok.extern.slf4j.Slf4j;
import org.example.employee.dto.CredentialExistsResponse;
import org.example.employee.dto.SyncCredentialRequest;
import org.example.employee.exception.DuplicateResourceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
@Slf4j
public class AuthServiceClient {

    private final RestClient restClient;
    private final boolean enabled;

    public AuthServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.auth-service.base-url:http://auth-service}") String baseUrl,
            @Value("${clients.auth-service.enabled:true}") boolean enabled) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.enabled = enabled;
    }

    public boolean existsByUsername(String username) {
        if (!enabled) {
            return false;
        }
        CredentialExistsResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/credentials/exists/username")
                        .queryParam("username", username)
                        .build())
                .retrieve()
                .body(CredentialExistsResponse.class);
        return response != null && response.isExists();
    }

    public boolean existsByEmail(String email) {
        if (!enabled) {
            return false;
        }
        CredentialExistsResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/credentials/exists/email")
                        .queryParam("email", email)
                        .build())
                .retrieve()
                .body(CredentialExistsResponse.class);
        return response != null && response.isExists();
    }

    public void syncCredential(
            Long subjectId,
            String username,
            String email,
            String passwordHash,
            boolean accountEnabled,
            int tokenVersion) {
        if (!enabled) {
            return;
        }
        SyncCredentialRequest payload = SyncCredentialRequest.builder()
                .subjectId(subjectId)
                .username(username)
                .email(email)
                .passwordHash(passwordHash)
                .enabled(accountEnabled)
                .tokenVersion(tokenVersion)
                .build();
        try {
            restClient.put()
                    .uri("/internal/credentials")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict ex) {
            throw new DuplicateResourceException("Username or email is already registered in auth-service");
        }
    }

    public void deleteCredential(Long subjectId) {
        if (!enabled) {
            return;
        }
        try {
            restClient.delete()
                    .uri("/internal/credentials/{subjectId}", subjectId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to delete credential in auth-service for subjectId {}: {}", subjectId, ex.getMessage());
        }
    }
}
