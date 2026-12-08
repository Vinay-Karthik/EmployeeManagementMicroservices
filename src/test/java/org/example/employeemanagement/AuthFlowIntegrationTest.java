package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.exception.InvalidJwtException;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.AttendanceRepository;
import org.example.employeemanagement.repository.DepartmentRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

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
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        attendanceRepository.deleteAll();
        employeeRepository.deleteAll();
        adminRepository.deleteAll();
        departmentRepository.deleteAll();

        adminRepository.save(Admin.builder()
                .username("admin")
                .name("Admin")
                .email("admin@example.com")
                .password(passwordEncoder.encode("adminpass123"))
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .createdAt(Instant.now())
                .build());

        MvcResult adminLogin = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("admin", "adminpass123")))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = body(adminLogin).get("accessToken").asText();
    }

    @Test
    void createEmployeeReturnsIdAndLoginGrantsAccessToProtectedEndpoints() throws Exception {
        // Unauthenticated caller cannot create employees.
        mockMvc.perform(post("/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("anon", "Anon", "anon@example.com", "password123", "2025-01-15")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("alice", "Alice", "alice@example.com", "password123", "2025-01-15")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employee_Id").isNumber())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("ROLE_EMPLOYEE"))
                .andExpect(jsonPath("$.departmentId").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        MvcResult loggedIn = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("alice", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.role").value("ROLE_EMPLOYEE"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        JsonNode loginJson = body(loggedIn);
        String accessToken = loginJson.get("accessToken").asText();

        mockMvc.perform(get("/employees"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void loginReturnsTokenAndRejectsBadCredentialsAndDuplicates() throws Exception {
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("bob", "Bob", "bob@example.com", "password123", "2025-01-15")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("bob", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        // Wrong password is rejected with 401 Unauthorized JSON ErrorResponse.
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("bob", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid username or password"));

        // Duplicate employee username is rejected.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("bob", "Bob Clone", "other@example.com", "password123", "2025-01-15")))
                .andExpect(status().isConflict());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("dave", "Dave", "dave@example.com", "password123", "2025-01-15")))
                .andExpect(status().isCreated());

        MvcResult loggedIn = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("dave", "password123")))
                .andExpect(status().isOk())
                .andReturn();

        String token = body(loggedIn).get("accessToken").asText();
        int index = token.length() / 2;
        char replacement = 'a';
        if (token.charAt(index) == 'a') {
            replacement = 'b';
        }
        String tampered = token.substring(0, index) + replacement + token.substring(index + 1);

        InvalidJwtException ex = assertThrows(InvalidJwtException.class, () ->
                mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + tampered)));
        assertEquals("Invalid access token", ex.getMessage());
    }

    @Test
    void employeesCannotWriteDepartmentsOrCreateEmployeesButAdminsCan() throws Exception {
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("carol", "Carol", "carol@example.com", "password123", "2025-01-15")))
                .andExpect(status().isCreated());

        MvcResult employeeLogin = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("carol", "password123")))
                .andExpect(status().isOk())
                .andReturn();

        String employeeAccessToken = body(employeeLogin).get("accessToken").asText();

        mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + employeeAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Engineering\",\"code\":\"ENG\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + employeeAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("carol2", "Carol Two", "carol2@example.com", "password123", "2025-01-15")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Engineering\",\"code\":\"ENG\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Engineering"));
    }

    @Test
    void adminOnlyEndpointsStaySeparateFromEmployeesAndPasswordChangeInvalidatesOldTokens() throws Exception {
        assertEquals(0, employeeRepository.count());
        assertEquals(1, adminRepository.count());

        mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/admins").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].username").value("admin"));

        mockMvc.perform(get("/admins/me").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));

        mockMvc.perform(put("/admins/me")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Admin Updated",
                                "email", "admin.updated@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Admin Updated"))
                .andExpect(jsonPath("$.email").value("admin.updated@example.com"));

        // Admin cannot hit employee-only self-service endpoints even if IDs match (403).
        mockMvc.perform(put("/employees/me")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Should Fail",
                                "email", "fail@example.com"))))
                .andExpect(status().isForbidden());

        // Admin creates a normal employee and employee logs in.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEmployeeBody("eve", "Eve", "eve@example.com", "password123", "2025-01-15")))
                .andExpect(status().isCreated());

        String eveToken = body(mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("eve", "password123")))
                .andExpect(status().isOk())
                .andReturn()).get("accessToken").asText();

        // Non-admin cannot access /admins endpoints (403).
        mockMvc.perform(get("/admins").header(AUTHORIZATION, "Bearer " + eveToken))
                .andExpect(status().isForbidden());

        // Admin changes password via shared POST /auth/change-password -> invalidates old JWT & allows login with new password.
        mockMvc.perform(post("/auth/change-password")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "adminpass123",
                                "newPassword", "newadminpass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password updated successfully"));

        InvalidJwtException invalidatedEx = assertThrows(InvalidJwtException.class, () ->
                mockMvc.perform(get("/admins/me").header(AUTHORIZATION, "Bearer " + adminToken)));
        assertEquals("Access token has been invalidated", invalidatedEx.getMessage());

        String newAdminToken = body(mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("admin", "newadminpass123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ROLE_ADMIN"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn()).get("accessToken").asText();

        mockMvc.perform(get("/admins/me").header(AUTHORIZATION, "Bearer " + newAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"));
    }

    private String createEmployeeBody(String username, String name, String email, String password, String hireDate) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "username", username,
                "name", name,
                "email", email,
                "password", password,
                "hireDate", hireDate));
    }

    private String loginBody(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(
                Map.of("username", username, "password", password));
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
