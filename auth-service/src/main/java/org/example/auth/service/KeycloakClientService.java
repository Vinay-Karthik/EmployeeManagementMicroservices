package org.example.auth.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.example.auth.client.KeycloakApiFeignClient;
import org.example.auth.dto.AuthResponse;
import org.example.auth.entity.Role;
import org.example.auth.exception.DuplicateResourceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Integrates auth-service with Keycloak's OpenID Connect token endpoint and Admin REST API via Feign.
 */
@Service
@Slf4j
public class KeycloakClientService {

    private final KeycloakApiFeignClient keycloakApi;
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final String realm;
    private final String clientId;
    private final String adminClientId;
    private final String adminClientSecret;

    public KeycloakClientService(
            KeycloakApiFeignClient keycloakApi,
            ObjectMapper objectMapper,
            @Value("${keycloak.enabled:true}") boolean enabled,
            @Value("${keycloak.realm:employee-management}") String realm,
            @Value("${keycloak.client-id:ems-api}") String clientId,
            @Value("${keycloak.admin-client-id:ems-admin-sync}") String adminClientId,
            @Value("${keycloak.admin-client-secret:ems-admin-sync-secret}") String adminClientSecret) {
        this.keycloakApi = keycloakApi;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.realm = realm;
        this.clientId = clientId;
        this.adminClientId = adminClientId;
        this.adminClientSecret = adminClientSecret;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public AuthResponse passwordGrantLogin(String username, String password) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", clientId);
        form.add("username", username);
        form.add("password", password);

        try {
            JsonNode tokenResponse = keycloakApi.fetchToken(realm, form);
            if (tokenResponse == null || !tokenResponse.hasNonNull("access_token")) {
                throw new BadCredentialsException("Authentication failed with Keycloak");
            }
            String accessToken = tokenResponse.get("access_token").asText();
            long expiresIn = tokenResponse.path("expires_in").asLong(900);
            Map<String, Object> claims = decodeJwtPayload(accessToken);
            String resolvedUsername = claims.get("preferred_username") instanceof String s && !s.isBlank()
                    ? s
                    : username;
            return AuthResponse.builder()
                    .accessToken(accessToken)
                    .tokenType("Bearer")
                    .expiresIn(expiresIn)
                    .username(resolvedUsername)
                    .role(extractPrimaryRole(claims))
                    .build();
        } catch (FeignException ex) {
            if (ex.status() >= 400 && ex.status() < 500) {
                throw new BadCredentialsException("Invalid username or password");
            }
            throw ex;
        }
    }

    public String ensureUser(
            Long uid,
            String username,
            String email,
            String rawPassword,
            boolean accountEnabled,
            Role role) {
        String bearer = bearerHeader(fetchAdminAccessToken());
        Optional<Map<String, Object>> existingUser = findUserByUsername(username, bearer);

        String userId;
        if (existingUser.isEmpty()) {
            userId = createUser(uid, username, email, rawPassword, accountEnabled, bearer);
        } else {
            userId = String.valueOf(existingUser.get().get("id"));
            updateUser(userId, uid, username, email, accountEnabled, existingUser.get(), bearer);
            if (rawPassword != null && !rawPassword.isBlank()) {
                resetPasswordInternal(userId, rawPassword, bearer);
            }
            if (!accountEnabled) {
                revokeSessionsInternal(userId, bearer);
            }
        }

        assignRealmRole(userId, role.name(), bearer);
        return userId;
    }

    public void changePassword(String keycloakId, String username, String currentPassword, String newPassword) {
        try {
            passwordGrantLogin(username, currentPassword);
        } catch (BadCredentialsException ex) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String bearer = bearerHeader(fetchAdminAccessToken());
        String targetUserId = keycloakId;
        if (targetUserId == null || targetUserId.isBlank()) {
            targetUserId = findUserByUsername(username, bearer)
                    .map(user -> String.valueOf(user.get("id")))
                    .orElseThrow(() -> new IllegalStateException("Keycloak user not found for username: " + username));
        }

        resetPasswordInternal(targetUserId, newPassword, bearer);
        revokeSessionsInternal(targetUserId, bearer);
    }

    public void deleteUser(String keycloakId, String username) {
        String bearer = bearerHeader(fetchAdminAccessToken());
        String targetUserId = keycloakId;
        if ((targetUserId == null || targetUserId.isBlank()) && username != null && !username.isBlank()) {
            targetUserId = findUserByUsername(username, bearer)
                    .map(user -> String.valueOf(user.get("id")))
                    .orElse(null);
        }
        if (targetUserId == null || targetUserId.isBlank()) {
            return;
        }
        try {
            keycloakApi.deleteUser(realm, targetUserId, bearer);
        } catch (FeignException.NotFound ignored) {
            // Idempotent delete
        }
    }

    private String fetchAdminAccessToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", adminClientId);
        form.add("client_secret", adminClientSecret);

        JsonNode tokenResponse = keycloakApi.fetchToken(realm, form);
        if (tokenResponse == null || !tokenResponse.hasNonNull("access_token")) {
            throw new IllegalStateException("Failed to obtain Keycloak admin access token");
        }
        return tokenResponse.get("access_token").asText();
    }

    private Optional<Map<String, Object>> findUserByUsername(String username, String bearer) {
        List<Map<String, Object>> users = keycloakApi.findUsersByUsername(realm, bearer, username, true);
        if (users == null || users.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(users.getFirst());
    }

    private String createUser(
            Long uid,
            String username,
            String email,
            String rawPassword,
            boolean accountEnabled,
            String bearer) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("firstName", username);
        payload.put("lastName", "User");
        payload.put("email", email);
        payload.put("emailVerified", true);
        payload.put("enabled", accountEnabled);
        payload.put("requiredActions", List.of());
        payload.put("attributes", Map.of("uid", List.of(String.valueOf(uid))));
        if (rawPassword != null && !rawPassword.isBlank()) {
            payload.put("credentials", List.of(Map.of(
                    "type", "password",
                    "value", rawPassword,
                    "temporary", false
            )));
        }

        ResponseEntity<Void> response;
        try {
            response = keycloakApi.createUser(realm, bearer, payload);
        } catch (FeignException ex) {
            throw translateKeycloakClientError(ex);
        }

        URI location = response.getHeaders().getLocation();
        if (location != null) {
            String path = location.getPath();
            int idx = path.lastIndexOf('/');
            if (idx >= 0 && idx + 1 < path.length()) {
                return path.substring(idx + 1);
            }
        }
        return findUserByUsername(username, bearer)
                .map(u -> String.valueOf(u.get("id")))
                .orElseThrow(() -> new IllegalStateException("Created Keycloak user ID could not be resolved"));
    }

    private void updateUser(
            String userId,
            Long uid,
            String username,
            String email,
            boolean accountEnabled,
            Map<String, Object> existingUser,
            String bearer) {
        Map<String, Object> attributes = new HashMap<>();
        if (existingUser.get("attributes") instanceof Map<?, ?> existingAttrs) {
            existingAttrs.forEach((k, v) -> attributes.put(String.valueOf(k), v));
        }
        attributes.put("uid", List.of(String.valueOf(uid)));

        Map<String, Object> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("firstName", existingUser.get("firstName") instanceof String fn && !fn.isBlank() ? fn : username);
        payload.put("lastName", existingUser.get("lastName") instanceof String ln && !ln.isBlank() ? ln : "User");
        payload.put("email", email);
        payload.put("emailVerified", true);
        payload.put("enabled", accountEnabled);
        payload.put("requiredActions", List.of());
        payload.put("attributes", attributes);

        try {
            keycloakApi.updateUser(realm, userId, bearer, payload);
        } catch (FeignException ex) {
            throw translateKeycloakClientError(ex);
        }
    }

    private void assignRealmRole(String userId, String roleName, String bearer) {
        Map<String, Object> roleRep = keycloakApi.getRealmRole(realm, roleName, bearer);
        if (roleRep == null) {
            return;
        }
        keycloakApi.assignRealmRoles(realm, userId, bearer, List.of(roleRep));
    }

    private void resetPasswordInternal(String userId, String newPassword, String bearer) {
        keycloakApi.resetPassword(
                realm,
                userId,
                bearer,
                Map.of("type", "password", "value", newPassword, "temporary", false));
    }

    private void revokeSessionsInternal(String userId, String bearer) {
        try {
            keycloakApi.logoutUser(realm, userId, bearer);
        } catch (Exception ex) {
            log.warn("Failed to revoke Keycloak sessions for user {}: {}", userId, ex.getMessage());
        }
    }

    private RuntimeException translateKeycloakClientError(FeignException ex) {
        String detail = extractKeycloakErrorMessage(ex);
        if (ex.status() == 409) {
            return new DuplicateResourceException(detail);
        }
        if (ex.status() == 400) {
            return new IllegalArgumentException(detail);
        }
        return ex;
    }

    private String extractKeycloakErrorMessage(FeignException ex) {
        String body = ex.contentUTF8();
        if (body != null && !body.isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(body);
                if (node.hasNonNull("errorMessage")) {
                    return node.get("errorMessage").asText();
                }
                if (node.hasNonNull("error_description")) {
                    return node.get("error_description").asText();
                }
            } catch (Exception ignored) {
                // Fall back to status text below
            }
        }
        return "Keycloak rejected request (" + ex.status() + ")";
    }

    private Map<String, Object> decodeJwtPayload(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) {
                return Map.of();
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            return objectMapper.readValue(new String(decoded, StandardCharsets.UTF_8), new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String extractPrimaryRole(Map<String, Object> claims) {
        if (claims.get("realm_access") instanceof Map<?, ?> realmAccess
                && realmAccess.get("roles") instanceof List<?> roles) {
            if (roles.contains(Role.ROLE_ADMIN.name())) {
                return Role.ROLE_ADMIN.name();
            }
            if (roles.contains(Role.ROLE_EMPLOYEE.name())) {
                return Role.ROLE_EMPLOYEE.name();
            }
        }
        return Role.ROLE_EMPLOYEE.name();
    }

    private static String bearerHeader(String token) {
        return "Bearer " + token;
    }
}
