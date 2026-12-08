package org.example.employeemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AsyncEmailNotificationIntegrationTest {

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
    private SalaryStructureRepository salaryStructureRepository;

    @Autowired
    private PayslipRepository payslipRepository;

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
        payslipRepository.deleteAll();
        salaryStructureRepository.deleteAll();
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
    }

    @Test
    void asyncEventLogsAreWrittenOnEmployeeCreateLeaveDecisionsAndPayrollGeneration(CapturedOutput output) throws Exception {
        // 1. Create employee -> logs EmployeeCreatedEvent asynchronously after commit
        MvcResult empRes = mockMvc.perform(post("/employees")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "nora",
                                "name", "Nora Foster",
                                "email", "nora@example.com",
                                "password", "password123",
                                "hireDate", "2025-01-01"))))
                .andExpect(status().isCreated())
                .andReturn();
        long empId = body(empRes).get("employee_Id").asLong();
        String noraToken = login("nora", "password123");

        // 2. Apply & Approve leave 1 + Apply & Reject leave 2 -> logs LeaveDecisionEvent asynchronously
        MvcResult leave1 = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + noraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2026-11-02",
                                "endDate", "2026-11-02"))))
                .andExpect(status().isCreated())
                .andReturn();
        long leave1Id = body(leave1).get("id").asLong();
        mockMvc.perform(patch("/leaves/" + leave1Id + "/approve")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Approved!"))))
                .andExpect(status().isOk());

        MvcResult leave2 = mockMvc.perform(post("/leaves")
                        .header(AUTHORIZATION, "Bearer " + noraToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", "2026-11-04",
                                "endDate", "2026-11-04"))))
                .andExpect(status().isCreated())
                .andReturn();
        long leave2Id = body(leave2).get("id").asLong();
        mockMvc.perform(patch("/leaves/" + leave2Id + "/reject")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Busy sprint"))))
                .andExpect(status().isOk());

        // 3. Configure salary and generate payroll -> logs PayslipGeneratedEvent asynchronously
        mockMvc.perform(put("/employees/" + empId + "/salary-structure")
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "baseSalary", 4000.00,
                                "taxRatePercent", 10.00,
                                "effectiveFrom", "2025-01-01"))))
                .andExpect(status().isOk());

        MvcResult payslipRes = mockMvc.perform(post("/payroll/employees/" + empId)
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isCreated())
                .andReturn();
        long payslipId = body(payslipRes).get("id").asLong();

        String expectedEmployeeLog = "Employee created: id=" + empId + ", username=nora, email=nora@example.com";
        String expectedApproveLog = "Leave request " + leave1Id + " APPROVED for employee " + empId;
        String expectedRejectLog = "Leave request " + leave2Id + " REJECTED for employee " + empId;
        String expectedPayslipLog = "Payslip " + payslipId + " generated for employee " + empId + " (2026-11, netPay=3600.00)";

        String logs = waitForLogs(output, expectedEmployeeLog, expectedApproveLog, expectedRejectLog, expectedPayslipLog);
        assertTrue(logs.contains(expectedEmployeeLog));
        assertTrue(logs.contains(expectedApproveLog));
        assertTrue(logs.contains("notes=Approved!"));
        assertTrue(logs.contains(expectedRejectLog));
        assertTrue(logs.contains("notes=Busy sprint"));
        assertTrue(logs.contains(expectedPayslipLog));
    }

    private String waitForLogs(CapturedOutput output, String... tokens) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        String content = "";
        while (System.currentTimeMillis() < deadline) {
            content = output.getOut();
            boolean allPresent = true;
            for (String token : tokens) {
                if (!content.contains(token)) {
                    allPresent = false;
                    break;
                }
            }
            if (allPresent) {
                return content;
            }
            Thread.sleep(50);
        }
        return content;
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
