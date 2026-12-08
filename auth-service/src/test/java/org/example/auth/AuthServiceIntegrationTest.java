package org.example.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.auth.entity.Admin;
import org.example.auth.entity.Role;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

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
    private PasswordEncoder passwordEncoder;

    private Admin seededAdmin;

    @BeforeEach
    void setUp() {
        userCredentialRepository.deleteAll();
        adminRepository.deleteAll();

        seededAdmin = adminRepository.save(Admin.builder()
                .username("admin")
                .name("System Admin")
                .email("admin@example.com")
                .password(passwordEncoder.encode("adminpass123"))
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .build());
    }

    @Test
    void adminLoginProfileAndChangePasswordInvalidatesOldToken() throws Exception {
        String token = login("admin", "adminpass123");

        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));

        mockMvc.perform(get("/internal/admins/{id}", seededAdmin.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.name").value("System Admin"));

        mockMvc.perform(post("/internal/admins/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(seededAdmin.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(seededAdmin.getId()))
                .andExpect(jsonPath("$[0].email").value("admin@example.com"));

        mockMvc.perform(put("/admins/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Updated Admin",
                                "email", "updated.admin@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Admin"));

        mockMvc.perform(post("/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "adminpass123",
                                "newPassword", "newpass1234"))))
                .andExpect(status().isOk());

        // Old JWT is invalidated because tokenVersion was incremented
        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        String newToken = login("admin", "newpass1234");
        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void internalCredentialSyncAllowsEmployeeLoginAndBlocksNonAdminFromAdminsEndpoint() throws Exception {
        mockMvc.perform(put("/internal/credentials")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subjectId", 101L,
                                "username", "alice",
                                "email", "alice@example.com",
                                "passwordHash", passwordEncoder.encode("alicepass123"),
                                "enabled", true,
                                "tokenVersion", 0))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/credentials/exists/username").param("username", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));

        String aliceToken = login("alice", "alicepass123");

        mockMvc.perform(get("/admins/me").header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
