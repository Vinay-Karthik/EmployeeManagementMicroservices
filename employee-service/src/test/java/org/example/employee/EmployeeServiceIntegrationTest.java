package org.example.employee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employee.client.AuthServiceClient;
import org.example.employee.event.EmployeeCreatedEvent;
import org.example.employee.event.EmployeeCredentialSyncEvent;
import org.example.employee.event.EmployeeDeletedEvent;
import org.example.employee.repository.DepartmentRepository;
import org.example.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeeServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @MockitoBean
    private AuthServiceClient authServiceClient;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();
        when(authServiceClient.existsByUsername(anyString())).thenReturn(false);
        when(authServiceClient.existsByEmail(anyString())).thenReturn(false);
        when(authServiceClient.syncCredential(anyLong(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(Optional.of("kc-emp-id"));
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void departmentAndEmployeeCrudSyncsAuthAndPublishesKafkaEvent() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        MvcResult deptRes = mockMvc.perform(post("/departments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Engineering",
                                "code", "eng",
                                "description", "Core Engineering"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("ENG"))
                .andReturn();

        Long deptId = objectMapper.readTree(deptRes.getResponse().getContentAsString())
                .get("department_id").asLong();

        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "alice",
                                "password", "password123",
                                "name", "Alice Smith",
                                "email", "alice@example.com",
                                "jobTitle", "Software Engineer",
                                "hireDate", "2024-01-15",
                                "departmentId", deptId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.departmentCode").value("ENG"))
                .andReturn();

        JsonNode empJson = objectMapper.readTree(empRes.getResponse().getContentAsString());
        Long empId = empJson.get("employee_Id").asLong();

        verify(authServiceClient).syncCredential(eq(empId), eq("alice"), eq("alice@example.com"),
                eq("password123"), eq(true));
        assertThat(employeeRepository.findById(empId).orElseThrow().getKeycloakId()).isEqualTo("kc-emp-id");

        verify(kafkaTemplate).send(eq("employee.created"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeCreatedEvent event
                        && event.getEmployeeId().equals(empId)
                        && "alice".equals(event.getUsername())
                        && "alice@example.com".equals(event.getEmail())));

        mockMvc.perform(delete("/departments/" + deptId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        String aliceToken = registerToken("alice-token", empId, "alice", "ROLE_EMPLOYEE");
        String bobToken = registerToken("bob-token", empId + 999, "bob", "ROLE_EMPLOYEE");

        mockMvc.perform(get("/employees/" + empId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Smith"));

        mockMvc.perform(get("/employees/" + empId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Legacy spoofed X-User-* headers alone are rejected without Bearer JWT
        mockMvc.perform(get("/employees/" + empId)
                        .header("X-User-Id", String.valueOf(empId))
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "bob",
                                "password", "password123",
                                "name", "Bob",
                                "email", "bob@example.com",
                                "hireDate", "2024-02-01"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));

        String internalToken = registerToken("internal-token", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE");

        mockMvc.perform(get("/internal/employees/" + empId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/employees/" + empId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/employees/" + empId)
                        .header("Authorization", "Bearer " + internalToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/employees/" + empId)
                        .header("Authorization", "Bearer " + internalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.departmentCode").value("ENG"));

        mockMvc.perform(post("/internal/employees/batch")
                        .header("Authorization", "Bearer " + internalToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(empId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(empId));

        mockMvc.perform(get("/internal/employees/active")
                        .header("Authorization", "Bearer " + internalToken)
                        .param("date", "2024-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(empId));
    }

    @Test
    void updateEmployeeEmailChangePublishesCredentialSyncEvent() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "charlie",
                                "password", "password123",
                                "name", "Charlie Brown",
                                "email", "charlie@example.com",
                                "hireDate", "2024-03-01"))))
                .andExpect(status().isCreated())
                .andReturn();

        Long empId = objectMapper.readTree(empRes.getResponse().getContentAsString())
                .get("employee_Id").asLong();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/employees/" + empId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Charlie Brown Jr",
                                "email", "charlie.new@example.com",
                                "hireDate", "2024-03-01"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Charlie Brown Jr"))
                .andExpect(jsonPath("$.email").value("charlie.new@example.com"));

        verify(kafkaTemplate).send(eq("employee.credential-sync"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeCredentialSyncEvent event
                        && event.getSubjectId().equals(empId)
                        && "charlie".equals(event.getUsername())
                        && "charlie.new@example.com".equals(event.getEmail())
                        && Boolean.TRUE.equals(event.getEnabled())));
    }

    @Test
    void deleteEmployeeRunsLifecycleChecksAndPublishesDeletedEvent() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "dana",
                                "password", "password123",
                                "name", "Dana White",
                                "email", "dana@example.com",
                                "hireDate", "2024-04-01"))))
                .andExpect(status().isCreated())
                .andReturn();

        Long empId = objectMapper.readTree(empRes.getResponse().getContentAsString())
                .get("employee_Id").asLong();

        mockMvc.perform(delete("/employees/" + empId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(employeeRepository.existsById(empId)).isFalse();
        verify(kafkaTemplate).send(eq("employee.deleted"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeDeletedEvent event
                        && event.getEmployeeId().equals(empId)));
    }

    @Test
    void createEmployeeRejectsUsernameWithSpaces() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "Vinay karthik",
                                "password", "password123",
                                "name", "Vinay karthik",
                                "email", "vinaykarthik@example.com",
                                "hireDate", "2025-01-15"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Username may only contain letters, numbers, dots, underscores, and hyphens (no spaces)"));
    }

    private String registerToken(String token, Long uid, String username, String role) {
        var builder = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("kc-" + username)
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        if (uid != null) {
            builder.claim("uid", uid);
        }
        when(jwtDecoder.decode(token)).thenReturn(builder.build());
        return token;
    }
}
