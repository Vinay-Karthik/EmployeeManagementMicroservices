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

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3LeaveManagementIntegrationTest {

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
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private LeaveBalanceRepository leaveBalanceRepository;

    @Autowired
    private LeavePolicyRepository leavePolicyRepository;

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
        leaveRequestRepository.deleteAll();
        leaveBalanceRepository.deleteAll();
        attendanceRepository.deleteAll();
        holidayRepository.deleteAll();
        employeeRepository.findAll().forEach(e -> {
            e.setDepartment(null);
            employeeRepository.save(e);
        });
        employeeRepository.deleteAll();
        adminRepository.deleteAll();
        departmentRepository.deleteAll();

        // Restore default CASUAL policy in case a test updated it
        leavePolicyRepository.findByLeaveType(LeaveType.CASUAL).ifPresent(p -> {
            p.setAnnualAllowance(new BigDecimal("5.00"));
            p.setPaid(true);
            p.setCarryForwardMax(BigDecimal.ZERO.setScale(2));
            p.setRequiresApproval(true);
            leavePolicyRepository.save(p);
        });
    }

    @Test
    void leaveApplicationBusinessDaysHalfDayOverlapAndAdminApprovalWithAttendanceSync() throws Exception {
        long deptId = createDepartment("Engineering", "ENG");
        long devId = createEmployee("dev", "Dev User", "dev@example.com", "2025-01-01", deptId);
        long peerId = createEmployee("peer", "Peer User", "peer@example.com", "2025-01-01", deptId);

        String devToken = login("dev", "password123");
        String peerToken = login("peer", "password123");

        // Holiday on 2026-11-26 (Thursday)
        mockMvc.perform(post("/holidays")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2026-11-26",
                                "name", "Thanksgiving",
                                "paid", true))))
                .andExpect(status().isCreated());

        // Weekend-only leave request fails 400
        mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-11-28",
                                "endDate", "2026-11-29",
                                "reason", "Weekend"))))
                .andExpect(status().isBadRequest());

        // Multi-day half-day request fails 400
        mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-12-01",
                                "endDate", "2026-12-02",
                                "halfDay", true))))
                .andExpect(status().isBadRequest());

        // Apply Wed 2026-11-25 to Sun 2026-11-29 -> 2 working days (Wed & Fri; skips Thu holiday & Sat/Sun)
        MvcResult applyRes = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-11-25",
                                "endDate", "2026-11-29",
                                "reason", "Family trip"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalDays").value(2.0))
                .andReturn();
        long leaveId = body(applyRes).get("id").asLong();

        // Balance reflects 2 pending days with optimized non-repeated employee/year fields
        mockMvc.perform(get("/leaves/balances/" + devId).param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(devId))
                .andExpect(jsonPath("$.employeeName").value("Dev User"))
                .andExpect(jsonPath("$.leaveYear").value(2026))
                .andExpect(jsonPath("$.balances[0].employeeId").doesNotExist())
                .andExpect(jsonPath("$.balances[0].employeeCode").doesNotExist())
                .andExpect(jsonPath("$.balances[0].employeeName").doesNotExist())
                .andExpect(jsonPath("$.balances[0].leaveYear").doesNotExist())
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].allocatedDays").value(20.0))
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].pendingDays").value(2.0))
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].remainingDays").value(18.0));

        // Peer cannot view dev's balances (403), while admin can (200)
        mockMvc.perform(get("/leaves/balances/" + devId).param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + peerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/leaves/balances/" + devId).param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(devId));

        // Overlapping request on 2026-11-27 returns 409 Conflict
        mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", "2026-11-27",
                                "endDate", "2026-11-27",
                                "reason", "Overlap"))))
                .andExpect(status().isConflict());

        // Half-day single working day request (2026-12-01 Tuesday) = 0.5 days
        mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", "2026-12-01",
                                "endDate", "2026-12-01",
                                "halfDay", true,
                                "reason", "Doctor visit"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalDays").value(0.5))
                .andExpect(jsonPath("$.halfDay").value(true));

        // Peer cannot see dev's leave request in GET /leaves, nor approve it (403)
        mockMvc.perform(get("/leaves")
                        .header(AUTHORIZATION, "Bearer " + peerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(patch("/leaves/" + leaveId + "/approve")
                        .header(AUTHORIZATION, "Bearer " + peerToken))
                .andExpect(status().isForbidden());

        // Dev cannot self-approve even if trying
        mockMvc.perform(patch("/leaves/" + leaveId + "/approve")
                        .header(AUTHORIZATION, "Bearer " + devToken))
                .andExpect(status().isForbidden());

        // Admin sees dev's requests and approves leaveId
        mockMvc.perform(get("/leaves")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(patch("/leaves/" + leaveId + "/approve")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Enjoy your break"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approverRole").value("ROLE_ADMIN"))
                .andExpect(jsonPath("$.decisionNotes").value("Enjoy your break"));

        // Balance moved from pending (2) to used (2)
        mockMvc.perform(get("/leaves/balances/" + devId).param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].usedDays").value(2.0))
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].pendingDays").value(0.0))
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].remainingDays").value(18.0));

        // Attendance was synced as ON_LEAVE for 2026-11-25 and 2026-11-27 (not 2026-11-26 holiday)
        assertEquals(AttendanceStatus.ON_LEAVE,
                attendanceRepository.findByEmployeeIdAndDate(devId, LocalDate.of(2026, 11, 25)).orElseThrow().getStatus());
        assertTrue(attendanceRepository.findByEmployeeIdAndDate(devId, LocalDate.of(2026, 11, 26)).isEmpty());
        assertEquals(AttendanceStatus.ON_LEAVE,
                attendanceRepository.findByEmployeeIdAndDate(devId, LocalDate.of(2026, 11, 27)).orElseThrow().getStatus());

        // Absent scheduler on 2026-11-25 does not overwrite dev's ON_LEAVE record
        attendanceService.markAbsentForDate(LocalDate.of(2026, 11, 25));
        assertEquals(AttendanceStatus.ON_LEAVE,
                attendanceRepository.findByEmployeeIdAndDate(devId, LocalDate.of(2026, 11, 25)).orElseThrow().getStatus());

        assertEquals(1, employeeRepository.findById(peerId).stream().count());
    }

    @Test
    void rejectionCancellationQuotaCheckCarryForwardAndPolicyUpdateWork() throws Exception {
        long empId = createEmployee("sara", "Sara Lee", "sara@example.com", "2025-01-01", null);
        String saraToken = login("sara", "password123");

        // Request exceeding CASUAL quota (5.00) -> Mon 2026-11-02 to Mon 2026-11-09 (6 weekdays) fails 409
        mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + saraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", "2026-11-02",
                                "endDate", "2026-11-09"))))
                .andExpect(status().isConflict());

        // Valid 2-day CASUAL leave in the past, later rejected -> releases pendingDays
        MvcResult req1 = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + saraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", "2026-11-02",
                                "endDate", "2026-11-03",
                                "reason", "Personal"))))
                .andExpect(status().isCreated())
                .andReturn();
        long req1Id = body(req1).get("id").asLong();

        // Employee with pending leave request cannot be deleted (409 Conflict)
        mockMvc.perform(delete("/employees/" + empId).header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot delete employee with leave requests"));

        mockMvc.perform(patch("/leaves/" + req1Id + "/reject")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Sprint release week"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.approverRole").value("ROLE_ADMIN"));

        mockMvc.perform(get("/leaves/balances/" + empId).param("year", "2026")
                        .header(AUTHORIZATION, "Bearer " + saraToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances[?(@.leaveType=='CASUAL')].pendingDays").value(0.0))
                .andExpect(jsonPath("$.balances[?(@.leaveType=='CASUAL')].remainingDays").value(5.0));

        // Approved leave in the past cannot be cancelled
        MvcResult pastReq = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + saraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "SICK",
                                "startDate", "2025-03-03",
                                "endDate", "2025-03-03"))))
                .andExpect(status().isCreated())
                .andReturn();
        long pastId = body(pastReq).get("id").asLong();

        mockMvc.perform(patch("/leaves/" + pastId + "/approve")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/leaves/" + pastId + "/cancel")
                        .header(AUTHORIZATION, "Bearer " + saraToken))
                .andExpect(status().isConflict());

        // Approved leave on a future weekday can be cancelled, releasing usedDays and removing ON_LEAVE attendance
        LocalDate futureWeekday = nextWeekday(LocalDate.now().plusDays(7));
        MvcResult futureReq = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + saraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", futureWeekday.toString(),
                                "endDate", futureWeekday.toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        long futureId = body(futureReq).get("id").asLong();

        mockMvc.perform(patch("/leaves/" + futureId + "/approve")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertTrue(attendanceRepository.findByEmployeeIdAndDate(empId, futureWeekday).isPresent());

        mockMvc.perform(patch("/leaves/" + futureId + "/cancel")
                        .header(AUTHORIZATION, "Bearer " + saraToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertTrue(attendanceRepository.findByEmployeeIdAndDate(empId, futureWeekday).isEmpty());

        // Initialize next year's balances with carry-forward (only for employees, not admins)
        int baseYear = futureWeekday.getYear();
        mockMvc.perform(get("/leaves/balances/" + empId).param("year", String.valueOf(baseYear))
                        .header(AUTHORIZATION, "Bearer " + saraToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/leaves/balances/initialize").param("year", String.valueOf(baseYear + 1))
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(baseYear + 1))
                .andExpect(jsonPath("$.createdBalances").value((int) leavePolicyRepository.count()));

        mockMvc.perform(get("/leaves/balances/" + empId).param("year", String.valueOf(baseYear + 1))
                        .header(AUTHORIZATION, "Bearer " + saraToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances[?(@.leaveType=='ANNUAL')].allocatedDays").value(25.0));

        // Admin updates CASUAL policy (non-admin gets 403)
        mockMvc.perform(put("/leaves/policies/CASUAL")
                        .header(AUTHORIZATION, "Bearer " + saraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "annualAllowance", 7.0,
                                "paid", true,
                                "carryForwardMax", 2.0,
                                "requiresApproval", true))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/leaves/policies/CASUAL")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "annualAllowance", 7.0,
                                "paid", true,
                                "carryForwardMax", 2.0,
                                "requiresApproval", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annualAllowance").value(7.0))
                .andExpect(jsonPath("$.carryForwardMax").value(2.0));
    }

    private LocalDate nextWeekday(LocalDate date) {
        LocalDate d = date;
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.plusDays(1);
        }
        return d;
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

    private long createEmployee(
            String username,
            String name,
            String email,
            String hireDate,
            Long departmentId) throws Exception {
        var payload = new java.util.HashMap<String, Object>();
        payload.put("username", username);
        payload.put("name", name);
        payload.put("email", email);
        payload.put("password", "password123");
        payload.put("hireDate", hireDate);
        if (departmentId != null) {
            payload.put("departmentId", departmentId);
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
