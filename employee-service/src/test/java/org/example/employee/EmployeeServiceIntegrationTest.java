package org.example.employee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.example.employee.client.AuthServiceClient;
import org.example.employee.client.EmployeeLifecycleCheckClient;
import org.example.employee.event.EmployeeCreatedEvent;
import org.example.employee.event.EmployeeCredentialSyncEvent;
import org.example.employee.event.EmployeeDeletedEvent;
import org.example.employee.repository.DepartmentRepository;
import org.example.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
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
    private EmployeeLifecycleCheckClient lifecycleCheckClient;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${security.jwt.secret}")
    private String jwtSecret;

    @Value("${security.jwt.issuer}")
    private String jwtIssuer;

    @BeforeEach
    void setUp() {
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();
        when(authServiceClient.existsByUsername(anyString())).thenReturn(false);
        when(authServiceClient.existsByEmail(anyString())).thenReturn(false);
        when(lifecycleCheckClient.hasAttendanceRecords(anyLong())).thenReturn(false);
        when(lifecycleCheckClient.hasLeaveRequests(anyLong())).thenReturn(false);
        when(lifecycleCheckClient.hasPayslips(anyLong())).thenReturn(false);
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void departmentAndEmployeeCrudSyncsAuthAndPublishesKafkaEvent() throws Exception {
        String adminJwt = mintJwt(1L, "admin", "ROLE_ADMIN");

        MvcResult deptRes = mockMvc.perform(post("/departments")
                        .header("Authorization", "Bearer " + adminJwt)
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
                        .header("Authorization", "Bearer " + adminJwt)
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
                anyString(), eq(true), eq(0));
        verify(kafkaTemplate).send(eq("employee.created"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeCreatedEvent event
                        && event.getEmployeeId().equals(empId)
                        && "alice".equals(event.getUsername())
                        && "alice@example.com".equals(event.getEmail())));

        // Cannot delete department while employee is assigned
        mockMvc.perform(delete("/departments/" + deptId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isConflict());

        // Employee can access self via gateway headers, but not another employee
        mockMvc.perform(get("/employees/" + empId)
                        .header("X-User-Id", String.valueOf(empId))
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Smith"));

        mockMvc.perform(get("/employees/" + empId)
                        .header("X-User-Id", String.valueOf(empId + 999))
                        .header("X-Username", "bob")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isForbidden());

        // Employee blocked from creating employee
        mockMvc.perform(post("/employees")
                        .header("X-User-Id", String.valueOf(empId))
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "bob",
                                "password", "password123",
                                "name", "Bob",
                                "email", "bob@example.com",
                                "hireDate", "2024-02-01"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));

        // Internal batch and summary endpoints
        mockMvc.perform(get("/internal/employees/" + empId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.departmentCode").value("ENG"));

        mockMvc.perform(post("/internal/employees/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(empId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(empId));

        mockMvc.perform(get("/internal/employees/active").param("date", "2024-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(empId));
    }

    @Test
    void updateStatusTerminationIncrementsTokenVersionAndPublishesCredentialSyncEvent() throws Exception {
        String adminJwt = mintJwt(1L, "admin", "ROLE_ADMIN");

        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminJwt)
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

        mockMvc.perform(patch("/employees/" + empId + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employmentStatus", "TERMINATED",
                                "terminationDate", "2025-01-15"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.employmentStatus").value("TERMINATED"));

        verify(kafkaTemplate).send(eq("employee.credential-sync"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeCredentialSyncEvent event
                        && event.getSubjectId().equals(empId)
                        && "charlie".equals(event.getUsername())
                        && "charlie@example.com".equals(event.getEmail())
                        && event.getPasswordHash() == null
                        && Boolean.FALSE.equals(event.getEnabled())
                        && Integer.valueOf(1).equals(event.getTokenVersion())));
    }

    @Test
    void deleteEmployeeRunsLifecycleChecksAndPublishesDeletedEvent() throws Exception {
        String adminJwt = mintJwt(1L, "admin", "ROLE_ADMIN");

        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header("Authorization", "Bearer " + adminJwt)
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
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isNoContent());

        assertThat(employeeRepository.existsById(empId)).isFalse();
        verify(lifecycleCheckClient).hasAttendanceRecords(empId);
        verify(lifecycleCheckClient).hasLeaveRequests(empId);
        verify(lifecycleCheckClient).hasPayslips(empId);
        verify(kafkaTemplate).send(eq("employee.deleted"), eq(String.valueOf(empId)),
                argThat(payload -> payload instanceof EmployeeDeletedEvent event
                        && event.getEmployeeId().equals(empId)));
    }

    private String mintJwt(Long uid, String username, String role) {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim("uid", uid)
                .claim("role", role)
                .claim("tokenVersion", 0)
                .issuer(jwtIssuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(900)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }
}
