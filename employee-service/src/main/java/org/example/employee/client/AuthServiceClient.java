package org.example.employee.client;

import feign.FeignException;
import org.example.employee.dto.ChangePasswordRequest;
import org.example.employee.dto.CredentialExistsResponse;
import org.example.employee.dto.CredentialSyncResponse;
import org.example.employee.dto.SyncCredentialRequest;
import org.example.employee.exception.DuplicateResourceException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AuthServiceClient {

    private final ObjectProvider<AuthServiceFeignClient> feignClientProvider;
    private final boolean enabled;

    public AuthServiceClient(
            ObjectProvider<AuthServiceFeignClient> feignClientProvider,
            @Value("${clients.auth-service.enabled:true}") boolean enabled) {
        this.feignClientProvider = feignClientProvider;
        this.enabled = enabled;
    }

    public boolean existsByUsername(String username) {
        if (!enabled) {
            return false;
        }
        CredentialExistsResponse response = feignClientProvider.getObject().existsByUsername(username);
        return response != null && response.isExists();
    }

    public boolean existsByEmail(String email) {
        if (!enabled) {
            return false;
        }
        CredentialExistsResponse response = feignClientProvider.getObject().existsByEmail(email);
        return response != null && response.isExists();
    }

    public Optional<String> syncCredential(Long subjectId, String username, String email, String rawPassword, boolean accountEnabled) {
        if (!enabled) {
            return Optional.empty();
        }
        SyncCredentialRequest payload = SyncCredentialRequest.builder()
                .subjectId(subjectId)
                .username(username)
                .email(email)
                .rawPassword(rawPassword)
                .enabled(accountEnabled)
                .build();
        try {
            CredentialSyncResponse response = feignClientProvider.getObject().syncCredential(payload);
            return Optional.ofNullable(response).map(CredentialSyncResponse::keycloakId);
        } catch (FeignException.Conflict ex) {
            throw new DuplicateResourceException("Username or email is already registered in auth-service");
        } catch (FeignException.BadRequest ex) {
            throw new IllegalArgumentException("Invalid username or credential details for Keycloak provisioning");
        }
    }

    public void changePassword(Long subjectId, ChangePasswordRequest request) {
        if (!enabled) {
            return;
        }
        try {
            feignClientProvider.getObject().changePassword(subjectId, request);
        } catch (FeignException.BadRequest ex) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
    }
}
