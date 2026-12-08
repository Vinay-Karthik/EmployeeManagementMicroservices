package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DomainLinkingIntegrationTest {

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

        adminToken = loginAndGetToken("admin", "adminpass123");
    }

    @Test
    void nonAdminCanOnlyAccessOwnEmployeeDetailsAndCannotViewOtherUsers() throws Exception {
        long aliceEmpId = createEmployee("alice", "Alice", "alice@example.com", "password123", "2025-01-15");
        long bobEmpId = createEmployee("bob", "Bob", "bob@example.com", "password123", "2025-01-15");

        long deptId = createDepartment("Engineering", "eng");
        assignDepartment(aliceEmpId, deptId);

        String aliceToken = loginAndGetToken("alice", "password123");

        // Non-admin GET /employees returns only their own employee record.
        mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].employee_Id").value(aliceEmpId))
                .andExpect(jsonPath("$.content[0].departmentCode").value("ENG"));

        // Non-admin GET /employees/{id} succeeds for own record, returns clean 403 ErrorResponse for another employee.
        mockMvc.perform(get("/employees/" + aliceEmpId).header(AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.departmentCode").value("ENG"));

        mockMvc.perform(get("/employees/" + bobEmpId).header(AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You do not have permission to access another user's details"))
                .andExpect(jsonPath("$.trace").doesNotExist());

        // Admin GET /employees returns all employees (alice + bob = 2; admin is stored separately in admins).
        mockMvc.perform(get("/employees").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void employeeCreateValidatesRequiredFieldsAndAdminAssignsDepartmentWithOnlyIds() throws Exception {
        long empId = createEmployee("johndoe", "John Doe", "john.doe@example.com", "password123", "2025-01-15");
        assertEquals(1, employeeRepository.count());

        // Missing required fields on POST /employees fail Bean Validation with 400 Bad Request.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Missing Fields\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Duplicate email on POST /employees returns 409 Conflict.
        mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "johnclone",
                                "name", "John Clone",
                                "email", "JOHN.DOE@example.com",
                                "password", "password123",
                                "hireDate", "2025-01-15"))))
                .andExpect(status().isConflict());

        assertEquals(1, employeeRepository.count());

        long engDeptId = createDepartment("Engineering", "ENG");

        // Admin assigns department using only employeeId and departmentId in the body.
        mockMvc.perform(put("/employees/assign-department")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "departmentId", engDeptId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee_Id").value(empId))
                .andExpect(jsonPath("$.name").value("John Doe"))
                .andExpect(jsonPath("$.hireDate").value("2025-01-15"))
                .andExpect(jsonPath("$.departmentId").value(engDeptId))
                .andExpect(jsonPath("$.departmentCode").value("ENG"));

        // Missing employeeId or departmentId on assign-department returns 400 Bad Request.
        mockMvc.perform(put("/employees/assign-department")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\":" + engDeptId + "}"))
                .andExpect(status().isBadRequest());

        // Non-admin cannot call PUT /employees/assign-department (403 Forbidden with clear message).
        String johnToken = loginAndGetToken("johndoe", "password123");
        mockMvc.perform(put("/employees/assign-department")
                        .header(AUTHORIZATION, "Bearer " + johnToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "departmentId", engDeptId))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));
    }

    @Test
    void attendanceEnforcesOwnershipForNonAdminAndTimeAndDeleteConstraints() throws Exception {
        long deptId = createDepartment("Payroll", "PAY");
        long carolId = createEmployee("carol", "Carol", "carol.hr@example.com", "password123", "2025-02-01");
        long bobId = createEmployee("bob", "Bob", "bob@example.com", "password123", "2025-02-01");
        assignDepartment(carolId, deptId);
        assignDepartment(bobId, deptId);

        // Omitting employeeId fails validation with 400 Bad Request.
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "date", "2026-11-30",
                                "checkIn", "08:55:00"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "date", "2026-11-30",
                                "checkOut", "17:30:00"))))
                .andExpect(status().isBadRequest());

        String carolToken = loginAndGetToken("carol", "password123");

        // Carol can check in for herself.
        MvcResult carolAtt = mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + carolToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", carolId,
                                "date", "2026-11-30",
                                "checkIn", "08:45:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andReturn();
        long carolAttId = body(carolAtt).get("attendance_id").asLong();

        // Non-admin Carol cannot check in for Bob (clean 403 ErrorResponse without trace).
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + carolToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkIn", "09:15:00"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You do not have permission to access another user's attendance"))
                .andExpect(jsonPath("$.trace").doesNotExist());

        // Admin checks in Bob.
        MvcResult bobAtt = mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkIn", "09:15:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(bobId))
                .andExpect(jsonPath("$.departmentCode").value("PAY"))
                .andExpect(jsonPath("$.status").value("LATE"))
                .andReturn();
        long bobAttId = body(bobAtt).get("attendance_id").asLong();

        // Duplicate check-in on same date returns 409 Conflict.
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkIn", "09:20:00"))))
                .andExpect(status().isConflict());

        // Check-out before or equal to check-in returns 400 Bad Request JSON ErrorResponse.
        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkOut", "08:00:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Check-out time must be after check-in time"));

        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkOut", "09:15:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Check-out time must be after check-in time"));

        // Non-admin Carol cannot check out for Bob (403 Forbidden), but Admin can.
        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + carolToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkOut", "17:30:00"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", bobId,
                                "date", "2026-11-30",
                                "checkOut", "17:30:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkOut").value("17:30:00"))
                .andExpect(jsonPath("$.status").value("LATE"));

        // Non-admin GET /attendance returns only Carol's records; Admin sees all 2.
        mockMvc.perform(get("/attendance").header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].employeeId").value(carolId));

        mockMvc.perform(get("/attendance").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        // Non-admin can view own attendance, receives 403 for Bob's attendance.
        mockMvc.perform(get("/attendance/employee/" + carolId).header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/attendance/employee/" + bobId).header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/attendance/" + carolAttId).header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(carolId));

        mockMvc.perform(get("/attendance/" + bobAttId).header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isForbidden());

        // Non-admin cannot delete attendance records; returns clear admin-only message.
        mockMvc.perform(delete("/attendance/" + bobAttId).header(AUTHORIZATION, "Bearer " + carolToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));

        // Cannot delete department with employees or employee with attendance (409 Conflict).
        mockMvc.perform(delete("/departments/" + deptId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot delete department with assigned employees"));

        mockMvc.perform(delete("/employees/" + bobId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot delete employee with attendance records"));
    }

    @Test
    void attendanceWorksForEmployeeWithoutDepartment() throws Exception {
        long noDeptEmpId = createEmployee("nodept", "No Dept", "nodept@example.com", "password123", "2025-02-01");
        String noDeptToken = loginAndGetToken("nodept", "password123");

        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + noDeptToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", noDeptEmpId,
                                "date", "2026-12-01",
                                "checkIn", "08:50:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(noDeptEmpId))
                .andExpect(jsonPath("$.departmentId").doesNotExist());

        mockMvc.perform(get("/attendance").header(AUTHORIZATION, "Bearer " + noDeptToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].employeeId").value(noDeptEmpId));

        mockMvc.perform(get("/attendance/employee/" + noDeptEmpId).header(AUTHORIZATION, "Bearer " + noDeptToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].employeeId").value(noDeptEmpId));
    }

    @Test
    void validationAndHttpErrorsReturnConsistentStatuses() throws Exception {
        mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"code\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put("/employees/1")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/employees/0").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(delete("/employees/99999").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).get("accessToken").asText();
    }

    private long createDepartment(String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/departments")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "code", code))))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).get("department_id").asLong();
    }

    private long createEmployee(String username, String name, String email, String password, String hireDate) throws Exception {
        MvcResult result = mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "name", name,
                                "email", email,
                                "password", password,
                                "hireDate", hireDate))))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).get("employee_Id").asLong();
    }

    private void assignDepartment(long empId, long deptId) throws Exception {
        mockMvc.perform(put("/employees/assign-department")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "departmentId", deptId))))
                .andExpect(status().isOk());
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
