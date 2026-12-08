package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.*;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class UserCacheIntegrationTest {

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

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        attendanceRepository.deleteAll();
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();
        adminRepository.deleteAll();

        adminRepository.save(Admin.builder()
                .username("admin")
                .name("Admin")
                .email("admin@example.com")
                .password(passwordEncoder.encode("adminpass123"))
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .createdAt(Instant.now())
                .build());
    }

    @Test
    void cachesEmployeeAndAdminLookupAcrossRepeatedRequestsAndEvictsOnUpdateAndDelete() throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "adminpass123"))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = body(loginRes).get("accessToken").asText();

        MvcResult deptRes = mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Engineering", "code", "ENG"))))
                .andExpect(status().isCreated())
                .andReturn();
        long deptId = body(deptRes).get("department_id").asLong();

        // Warm caches on first GET /departments/{id}.
        mockMvc.perform(get("/departments/" + deptId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ENG"));

        assertNotNull(Objects.requireNonNull(cacheManager.getCache("admins")).get("admin"));
        assertNotNull(Objects.requireNonNull(cacheManager.getCache("departments")).get(deptId));

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        // Next 4 requests hit both "admins" and "departments" caches -> 0 SQL statements executed.
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(get("/departments/" + deptId).header(AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("ENG"));
        }

        assertEquals(0L, stats.getPrepareStatementCount());

        // Create and update an employee -> evicts "users" cache entry for that employee.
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
        long empId = body(empRes).get("employee_Id").asLong();

        employeeRepository.findByUsername("alice");
        assertNotNull(Objects.requireNonNull(cacheManager.getCache("users")).get("alice"));

        mockMvc.perform(put("/employees/assign-department")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "departmentId", deptId))))
                .andExpect(status().isOk());

        assertNull(Objects.requireNonNull(cacheManager.getCache("users")).get("alice"));

        // Deleting department evicts "departments" cache entry.
        mockMvc.perform(delete("/employees/" + empId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/departments/" + deptId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertNull(Objects.requireNonNull(cacheManager.getCache("departments")).get(deptId));
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
