package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employeemanagement.entity.*;
import org.example.employeemanagement.repository.*;
import org.example.employeemanagement.service.AttendanceService;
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
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2AttendanceHolidaysIntegrationTest {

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
    private HolidayRepository holidayRepository;

    @Autowired
    private AttendanceService attendanceService;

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

        adminToken = login("admin", "adminpass123");
    }

    @AfterEach
    void tearDown() {
        cleanAllData();
    }

    private void cleanAllData() {
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        attendanceRepository.deleteAll();
        holidayRepository.deleteAll();
        employeeRepository.findAll().forEach(e -> {
            e.setDepartment(null);
            employeeRepository.save(e);
        });
        employeeRepository.deleteAll();
        adminRepository.deleteAll();
        departmentRepository.deleteAll();
    }

    @Test
    void checkOutComputesWorkMinutesOvertimeAndHalfDayStatusAndBlocksTerminated() throws Exception {
        long empId = createEmployee("alice", "Alice", "alice@example.com", "2025-01-10", null);
        String aliceToken = login("alice", "password123");

        // Regular day with 90 minutes overtime: 08:45 -> 18:15 = 570 minutes
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "date", "2026-11-02",
                                "checkIn", "08:45:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.markedBy").value("alice"));

        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "date", "2026-11-02",
                                "checkOut", "18:15:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.workMinutes").value(570))
                .andExpect(jsonPath("$.overtimeMinutes").value(90));

        // Short day (< 240 mins): 09:30 -> 12:30 = 180 minutes -> transitions from LATE to HALF_DAY
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "date", "2026-11-03",
                                "checkIn", "09:30:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"));

        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "date", "2026-11-03",
                                "checkOut", "12:30:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HALF_DAY"))
                .andExpect(jsonPath("$.workMinutes").value(180))
                .andExpect(jsonPath("$.overtimeMinutes").value(0));

        // Terminate employee -> admin trying to check-in for terminated employee gets 409 Conflict
        mockMvc.perform(patch("/employees/" + empId + "/status")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employmentStatus", "TERMINATED"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId,
                                "date", "2026-11-04",
                                "checkIn", "08:50:00"))))
                .andExpect(status().isConflict());
    }

    @Test
    void attendanceListManualEntryUpdateAndSecurityWork() throws Exception {
        long engId = createDepartment("Engineering", "ENG");
        long hrId = createDepartment("HR", "HR");

        long devId = createEmployee("dev1", "Dev One", "dev1@example.com", "2025-01-01", engId);
        long hrEmpId = createEmployee("hr1", "HR One", "hr1@example.com", "2025-01-01", hrId);

        String devToken = login("dev1", "password123");

        // Non-admin cannot create manual attendance
        mockMvc.perform(post("/attendance/manual")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", devId,
                                "date", "2026-11-02",
                                "status", "PRESENT"))))
                .andExpect(status().isForbidden());

        // Check-out without check-in on manual fails 400
        mockMvc.perform(post("/attendance/manual")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", devId,
                                "date", "2026-11-02",
                                "checkOut", "17:00:00",
                                "status", "PRESENT"))))
                .andExpect(status().isBadRequest());

        // Admin creates manual ABSENT record for dev1 and PRESENT record for hr1
        MvcResult absentRes = mockMvc.perform(post("/attendance/manual")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", devId,
                                "date", "2026-11-02",
                                "status", "ABSENT",
                                "notes", "No show"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ABSENT"))
                .andExpect(jsonPath("$.notes").value("No show"))
                .andExpect(jsonPath("$.markedBy").value("admin"))
                .andReturn();
        long absentId = body(absentRes).get("attendance_id").asLong();

        mockMvc.perform(post("/attendance/manual")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", hrEmpId,
                                "date", "2026-11-03",
                                "checkIn", "08:50:00",
                                "checkOut", "17:20:00",
                                "status", "PRESENT",
                                "notes", "Regular"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workMinutes").value(510))
                .andExpect(jsonPath("$.overtimeMinutes").value(30));

        // Admin corrects dev1's ABSENT record to PRESENT with times
        mockMvc.perform(put("/attendance/" + absentId)
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "checkIn", "09:00:00",
                                "checkOut", "17:00:00",
                                "status", "PRESENT",
                                "notes", "Corrected forgot to badge in"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.workMinutes").value(480))
                .andExpect(jsonPath("$.overtimeMinutes").value(0))
                .andExpect(jsonPath("$.notes").value("Corrected forgot to badge in"));

        // Admin lists all attendance records; employee only sees own attendance record
        mockMvc.perform(get("/attendance")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(get("/attendance")
                        .header(AUTHORIZATION, "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].employeeId").value(devId));
    }

    @Test
    void holidaysCrudMonthlySummaryAndAbsentSchedulerWork() throws Exception {
        long empId = createEmployee("bob", "Bob Builder", "bob@example.com", "2025-01-01", null);
        long newHireId = createEmployee("newhire", "New Hire", "newhire@example.com", "2026-12-01", null);
        String bobToken = login("bob", "password123");

        // November 2026 has 21 weekdays (Nov 1 is Sunday, Nov 30 is Monday).
        // Create 1 weekday holiday on 2026-11-26 (Thanksgiving Thursday) -> workingDaysInMonth becomes 20.
        MvcResult holidayRes = mockMvc.perform(post("/holidays")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-11-26",
                                "name", "Thanksgiving Day",
                                "paid", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Thanksgiving Day"))
                .andReturn();
        long holidayId = body(holidayRes).get("id").asLong();

        // Duplicate holiday date returns 409
        mockMvc.perform(post("/holidays")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-11-26",
                                "name", "Dup Holiday"))))
                .andExpect(status().isConflict());

        // Non-admin cannot create or delete holidays, but can list by year
        mockMvc.perform(post("/holidays")
                        .header(AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-12-25",
                                "name", "Christmas"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/holidays").param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        // Bob has 1 PRESENT day on 2026-11-02 (9h = 540 mins, 60 OT), 1 LATE on 2026-11-03 (4h = 240 mins -> LATE),
        // 1 ON_LEAVE on 2026-11-04
        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId, "date", "2026-11-02", "checkIn", "08:30:00"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId, "date", "2026-11-02", "checkOut", "17:30:00"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/attendance/check-in")
                        .header(AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId, "date", "2026-11-03", "checkIn", "09:10:00"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/attendance/check-out")
                        .header(AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId, "date", "2026-11-03", "checkOut", "13:10:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LATE"));

        mockMvc.perform(post("/attendance/manual")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", empId, "date", "2026-11-04", "status", "ON_LEAVE"))))
                .andExpect(status().isCreated());

        // Absent marking on weekend (2026-11-07 Saturday) -> 0
        assertEquals(0, attendanceService.markAbsentForDate(LocalDate.of(2026, 11, 7)));

        // Absent marking on holiday (2026-11-26 Thursday) -> 0
        assertEquals(0, attendanceService.markAbsentForDate(LocalDate.of(2026, 11, 26)));

        // Absent marking on 2026-11-05 (Thursday): marks bob only = 1 (skips newHire hired 2026-12-01; admins are separate)
        assertEquals(1, attendanceService.markAbsentForDate(LocalDate.of(2026, 11, 5)));
        // Idempotent re-run -> 0
        assertEquals(0, attendanceService.markAbsentForDate(LocalDate.of(2026, 11, 5)));

        // Summary for Bob in Nov 2026
        mockMvc.perform(get("/attendance/employee/" + empId + "/summary")
                        .param("year", "2026")
                        .param("month", "11")
                        .header(AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(empId))
                .andExpect(jsonPath("$.workingDaysInMonth").value(20))
                .andExpect(jsonPath("$.presentDays").value(1))
                .andExpect(jsonPath("$.lateDays").value(1))
                .andExpect(jsonPath("$.halfDays").value(0))
                .andExpect(jsonPath("$.absentDays").value(1))
                .andExpect(jsonPath("$.onLeaveDays").value(1))
                .andExpect(jsonPath("$.totalWorkMinutes").value(780))
                .andExpect(jsonPath("$.totalOvertimeMinutes").value(60));

        // Bob cannot view another employee's summary
        mockMvc.perform(get("/attendance/employee/" + newHireId + "/summary")
                        .param("year", "2026")
                        .param("month", "11")
                        .header(AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Admin can delete holiday
        mockMvc.perform(delete("/holidays/" + holidayId)
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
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

    private long createEmployee(String username, String name, String email, String hireDate, Long departmentId) throws Exception {
        Map<String, Object> payload;
        if (departmentId == null) {
            payload = Map.of("username", username, "name", name, "email", email, "password", "password123", "hireDate", hireDate);
        } else {
            payload = Map.of("username", username, "name", name, "email", email, "password", "password123", "hireDate", hireDate, "departmentId", departmentId);
        }

        MvcResult result = mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).get("employee_Id").asLong();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).get("accessToken").asText();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
