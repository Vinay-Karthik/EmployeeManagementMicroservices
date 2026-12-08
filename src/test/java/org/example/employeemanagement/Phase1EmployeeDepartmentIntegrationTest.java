package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.exception.InvalidJwtException;
import org.example.employeemanagement.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase1EmployeeDepartmentIntegrationTest {

    private static final String AUTHORIZATION = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private CacheManager cacheManager;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        cleanAllData();

        adminRepository.save(Admin.builder()
                .username("admin")
                .name("Admin")
                .email("admin@example.com")
                .password(passwordEncoder.encode("adminpass123"))
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .createdAt(Instant.now())
                .build());

        adminToken = login("admin", "adminpass123").get("accessToken").asText();
    }

    @AfterEach
    void tearDown() {
        cleanAllData();
    }

    private void cleanAllData() {
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        attendanceRepository.deleteAll();
        employeeRepository.findAll().forEach(e -> {
            e.setDepartment(null);
            employeeRepository.save(e);
        });
        employeeRepository.deleteAll();
        adminRepository.deleteAll();
        departmentRepository.deleteAll();
    }

    @Test
    void employeeCodeGenerationListAndUpdateWork() throws Exception {
        long engId = createDepartment("Engineering", "ENG", "Core product engineering", "CC-100");
        long hrId = createDepartment("Human Resources", "HR", "People operations", "CC-200");

        // Create lead with auto-generated employeeCode and custom jobTitle.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "lead1",
                                "name", "Sarah Connor",
                                "email", "sarah@example.com",
                                "password", "password123",
                                "hireDate", "2025-01-10",
                                "jobTitle", "Engineering Lead",
                                "phone", "+1-555-0100",
                                "employmentType", "FULL_TIME",
                                "departmentId", engId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCode").value(org.hamcrest.Matchers.startsWith("EMP-")))
                .andExpect(jsonPath("$.jobTitle").value("Engineering Lead"))
                .andExpect(jsonPath("$.employmentType").value("FULL_TIME"))
                .andExpect(jsonPath("$.employmentStatus").value("ACTIVE"));

        // Create developer with explicit employeeCode.
        MvcResult devRes = mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", "dev-007",
                                "username", "dev1",
                                "name", "John Matrix",
                                "email", "john@example.com",
                                "password", "password123",
                                "hireDate", "2025-02-01",
                                "jobTitle", "Backend Engineer",
                                "employmentType", "CONTRACT",
                                "departmentId", engId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCode").value("DEV-007"))
                .andReturn();
        long devId = body(devRes).get("employee_Id").asLong();

        // Duplicate employeeCode fails with 409 Conflict.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", "DEV-007",
                                "username", "dev2",
                                "name", "Dup Code",
                                "email", "dup@example.com",
                                "password", "password123",
                                "hireDate", "2025-02-01",
                                "departmentId", hrId))))
                .andExpect(status().isConflict());

        // List all employees as admin.
        mockMvc.perform(get("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        // Update employee without departmentId (nullable).
        mockMvc.perform(put("/employees/" + devId)
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "John Matrix Updated",
                                "email", "john@example.com",
                                "hireDate", "2025-02-01",
                                "jobTitle", "Senior Engineer"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentId").doesNotExist())
                .andExpect(jsonPath("$.jobTitle").value("Senior Engineer"));
    }

    @Test
    void employeeStatusTerminationDisablesAccountAndSelfServiceProfileAndPasswordWork() throws Exception {
        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "alice",
                                "name", "Alice",
                                "email", "alice@example.com",
                                "password", "password123",
                                "hireDate", "2025-01-15"))))
                .andExpect(status().isCreated())
                .andReturn();
        long aliceId = body(empRes).get("employee_Id").asLong();

        JsonNode aliceAuth = login("alice", "password123");
        String aliceToken = aliceAuth.get("accessToken").asText();

        // Self-service profile update.
        mockMvc.perform(put("/employees/me")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Alice Cooper",
                                "email", "alice.cooper@example.com",
                                "phone", "+1-555-0199"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Cooper"))
                .andExpect(jsonPath("$.email").value("alice.cooper@example.com"))
                .andExpect(jsonPath("$.phone").value("+1-555-0199"));

        // Admin calling employee-only /employees/me receives clear employee-owner 403 message.
        mockMvc.perform(put("/employees/me")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Admin Try",
                                "email", "admintry@example.com"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only the employee owner is allowed to perform this action"));

        // Change password rejects wrong current password.
        mockMvc.perform(post("/employees/me/change-password")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "wrongpass",
                                "newPassword", "newpassword123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        // Change password succeeds, invalidates old access token, and allows login with new password.
        mockMvc.perform(post("/employees/me/change-password")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "password123",
                                "newPassword", "newpassword123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password updated successfully"));

        InvalidJwtException invalidatedEx = assertThrows(InvalidJwtException.class, () ->
                mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + aliceToken)));
        assertEquals("Access token has been invalidated", invalidatedEx.getMessage());

        String newAliceToken = login("alice", "newpassword123").get("accessToken").asText();
        mockMvc.perform(get("/employees/" + aliceId).header(AUTHORIZATION, "Bearer " + newAliceToken))
                .andExpect(status().isOk());

        // Terminate Alice -> disables account and sets terminationDate.
        mockMvc.perform(patch("/employees/" + aliceId + "/status")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employmentStatus", "TERMINATED",
                                "terminationDate", "2026-12-01"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employmentStatus").value("TERMINATED"))
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.terminationDate").value("2026-12-01"));
    }

    @Test
    void departmentEmployeeListAndCountsWork() throws Exception {
        long deptId = createDepartment("Finance", "FIN", "Corporate finance", "CC-300");

        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "fin1",
                                "name", "Jane CFO",
                                "email", "jane@example.com",
                                "password", "password123",
                                "hireDate", "2025-01-05",
                                "departmentId", deptId))))
                .andExpect(status().isCreated());

        // GET /departments/{id} reflects employeeCount, description, costCenter, and active.
        mockMvc.perform(get("/departments/" + deptId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeCount").value(1))
                .andExpect(jsonPath("$.description").value("Corporate finance"))
                .andExpect(jsonPath("$.costCenter").value("CC-300"))
                .andExpect(jsonPath("$.active").value(true));

        // GET /departments/{id}/employees returns department employees for admin, 403 for employee.
        mockMvc.perform(get("/departments/" + deptId + "/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].username").value("fin1"));

        String empToken = login("fin1", "password123").get("accessToken").asText();
        mockMvc.perform(get("/departments/" + deptId + "/employees")
                        .header(AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));
    }

    private long createDepartment(String name, String code, String description, String costCenter) throws Exception {
        MvcResult result = mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "code", code,
                                "description", description,
                                "costCenter", costCenter))))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).get("department_id").asLong();
    }

    private JsonNode login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return body(result);
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
