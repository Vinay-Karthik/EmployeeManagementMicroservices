package org.example.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.auth.dto.AuthResponse;
import org.example.auth.entity.Admin;
import org.example.auth.entity.Role;
import org.example.auth.entity.UserCredential;
import org.example.auth.event.EmployeeAuthKafkaListener;
import org.example.auth.event.EmployeeCredentialSyncEvent;
import org.example.auth.event.EmployeeDeletedEvent;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.example.auth.service.KeycloakClientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private UserCredentialRepository userCredentialRepository;

    @Autowired
    private EmployeeAuthKafkaListener employeeAuthKafkaListener;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private KeycloakClientService keycloakClientService;

    private Admin seededAdmin;

    @BeforeEach
    void setUp() {
        userCredentialRepository.deleteAll();
        adminRepository.deleteAll();

        seededAdmin = adminRepository.save(Admin.builder()
                .username("admin")
                .name("System Admin")
                .email("admin@example.com")
                .keycloakId("kc-admin-1")
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .build());

        when(keycloakClientService.isEnabled()).thenReturn(true);
    }

    @Test
    void adminLoginProfileAndInternalAdminEndpointsValidateKeycloakTokens() throws Exception {
        when(keycloakClientService.passwordGrantLogin("admin", "adminpass123"))
                .thenReturn(AuthResponse.builder()
                        .accessToken("kc-admin-jwt")
                        .tokenType("Bearer")
                        .expiresIn(900)
                        .username("admin")
                        .role("ROLE_ADMIN")
                        .build());

        when(jwtDecoder.decode("kc-admin-jwt"))
                .thenReturn(buildJwt("kc-admin-1", seededAdmin.getId(), "admin", "ROLE_ADMIN"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "adminpass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("kc-admin-jwt"))
                .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));

        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer kc-admin-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));

        when(jwtDecoder.decode("kc-internal-jwt"))
                .thenReturn(buildJwt("kc-internal-sa", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE"));

        mockMvc.perform(get("/internal/admins/{id}", seededAdmin.getId()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/admins/{id}", seededAdmin.getId())
                        .header("Authorization", "Bearer kc-admin-jwt"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admins/me")
                        .header("Authorization", "Bearer kc-internal-jwt"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/admins/{id}", seededAdmin.getId())
                        .header("Authorization", "Bearer kc-internal-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.name").value("System Admin"));

        mockMvc.perform(post("/internal/admins/batch")
                        .header("Authorization", "Bearer kc-internal-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(seededAdmin.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(seededAdmin.getId()))
                .andExpect(jsonPath("$[0].email").value("admin@example.com"));

        when(keycloakClientService.ensureUser(
                eq(seededAdmin.getId()),
                eq("admin"),
                eq("updated.admin@example.com"),
                nullable(String.class),
                eq(true),
                eq(Role.ROLE_ADMIN)))
                .thenReturn("kc-admin-1");

        mockMvc.perform(put("/admins/me")
                        .header("Authorization", "Bearer kc-admin-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Updated Admin",
                                "email", "updated.admin@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Admin"));
    }

    @Test
    void rejectsInvalidKeycloakTokenAndInvalidCredentials() throws Exception {
        when(jwtDecoder.decode("bad-token")).thenThrow(new BadJwtException("Invalid token"));

        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized());

        when(keycloakClientService.passwordGrantLogin("admin", "wrong"))
                .thenThrow(new BadCredentialsException("Invalid username or password"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "wrong"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalCredentialSyncProvisionsKeycloakUserAndBlocksEmployeeFromAdminsEndpoint() throws Exception {
        when(jwtDecoder.decode("kc-internal-jwt"))
                .thenReturn(buildJwt("kc-internal-sa", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE"));

        when(keycloakClientService.ensureUser(
                eq(101L), eq("alice"), eq("alice@example.com"), eq("alicepass123"), eq(true), eq(Role.ROLE_EMPLOYEE)))
                .thenReturn("kc-alice-101");

        mockMvc.perform(put("/internal/credentials")
                        .header("Authorization", "Bearer kc-internal-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subjectId", 101L,
                                "username", "alice",
                                "email", "alice@example.com",
                                "rawPassword", "alicepass123",
                                "enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjectId").value(101))
                .andExpect(jsonPath("$.keycloakId").value("kc-alice-101"));

        mockMvc.perform(get("/internal/credentials/exists/username")
                        .header("Authorization", "Bearer kc-internal-jwt")
                        .param("username", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));

        when(jwtDecoder.decode("kc-alice-jwt"))
                .thenReturn(buildJwt("kc-alice-101", 101L, "alice", "ROLE_EMPLOYEE"));

        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer kc-alice-jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));
    }

    @Test
    void kafkaListenersSyncCredentialAndDeleteIdempotently() throws Exception {
        when(jwtDecoder.decode("kc-internal-jwt"))
                .thenReturn(buildJwt("kc-internal-sa", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE"));

        when(keycloakClientService.ensureUser(anyLong(), anyString(), anyString(), nullable(String.class), anyBoolean(), eq(Role.ROLE_EMPLOYEE)))
                .thenReturn("kc-bob-202");

        mockMvc.perform(put("/internal/credentials")
                        .header("Authorization", "Bearer kc-internal-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subjectId", 202L,
                                "username", "bob",
                                "email", "bob@example.com",
                                "rawPassword", "bobpass123",
                                "enabled", true))))
                .andExpect(status().isOk());

        employeeAuthKafkaListener.handleCredentialSync(EmployeeCredentialSyncEvent.builder()
                .subjectId(202L)
                .username("bob")
                .email("bob.new@example.com")
                .enabled(false)
                .updatedAt(Instant.now())
                .build());

        UserCredential afterUpdate = userCredentialRepository.findBySubjectId(202L).orElseThrow();
        assertThat(afterUpdate.getEmail()).isEqualTo("bob.new@example.com");
        assertThat(afterUpdate.isEnabled()).isFalse();

        employeeAuthKafkaListener.handleEmployeeDeleted(new EmployeeDeletedEvent(202L, Instant.now()));
        assertThat(userCredentialRepository.findBySubjectId(202L)).isEmpty();
        verify(keycloakClientService).deleteUser("kc-bob-202", "bob");

        employeeAuthKafkaListener.handleEmployeeDeleted(new EmployeeDeletedEvent(202L, Instant.now()));
        assertThat(userCredentialRepository.findBySubjectId(202L)).isEmpty();
    }

    private Jwt buildJwt(String sub, Long uid, String username, String role) {
        var builder = Jwt.withTokenValue("mock-jwt")
                .header("alg", "RS256")
                .subject(sub)
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        if (uid != null) {
            builder.claim("uid", uid);
        }
        return builder.build();
    }
}
