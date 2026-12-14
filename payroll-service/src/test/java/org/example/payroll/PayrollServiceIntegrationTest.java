package org.example.payroll;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.payroll.client.AttendanceServiceClient;
import org.example.payroll.client.EmployeeServiceClient;
import org.example.payroll.client.LeaveServiceClient;
import org.example.payroll.dto.AttendanceRecordSummary;
import org.example.payroll.dto.EmployeeSummary;
import org.example.payroll.dto.LeaveRequestSummary;
import org.example.payroll.entity.*;
import org.example.payroll.event.EmployeeDeletedEvent;
import org.example.payroll.event.EmployeeDeletedKafkaListener;
import org.example.payroll.event.PayslipGeneratedEvent;
import org.example.payroll.repository.PayslipRepository;
import org.example.payroll.repository.SalaryStructureRepository;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PayrollServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PayslipRepository payslipRepository;

    @Autowired
    private SalaryStructureRepository salaryStructureRepository;

    @Autowired
    private EmployeeDeletedKafkaListener employeeDeletedKafkaListener;

    @MockitoBean
    private EmployeeServiceClient employeeServiceClient;

    @MockitoBean
    private AttendanceServiceClient attendanceServiceClient;

    @MockitoBean
    private LeaveServiceClient leaveServiceClient;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private EmployeeSummary alice;
    private EmployeeSummary bob;

    @BeforeEach
    void setUp() {
        payslipRepository.deleteAll();
        salaryStructureRepository.deleteAll();

        alice = new EmployeeSummary(
                10L, "EMP-00010", "alice", "Alice Full", "alice@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2025, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);
        bob = new EmployeeSummary(
                11L, "EMP-00011", "bob", "Bob MidHire", "bob@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2026, 11, 16), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);

        when(employeeServiceClient.findById(10L)).thenReturn(Optional.of(alice));
        when(employeeServiceClient.findById(11L)).thenReturn(Optional.of(bob));
        when(employeeServiceClient.findByIds(anyCollection())).thenReturn(Map.of(10L, alice, 11L, bob));

        when(attendanceServiceClient.findHolidayDatesBetween(any(), any()))
                .thenReturn(Set.of(LocalDate.of(2026, 11, 26)));

        when(attendanceServiceClient.findByEmployeeIdAndDateBetween(eq(10L), any(), any()))
                .thenReturn(List.of(
                        new AttendanceRecordSummary(1L, 10L, LocalDate.of(2026, 11, 2), AttendanceStatus.PRESENT, 120),
                        new AttendanceRecordSummary(2L, 10L, LocalDate.of(2026, 11, 3), AttendanceStatus.ABSENT, 0)
                ));
        when(attendanceServiceClient.findByEmployeeIdAndDateBetween(eq(11L), any(), any()))
                .thenReturn(List.of());

        when(leaveServiceClient.findUnpaidLeaveTypes()).thenReturn(Set.of(LeaveType.UNPAID));
        when(leaveServiceClient.findApprovedLeavesOverlapping(any(), any()))
                .thenReturn(List.of(
                        new LeaveRequestSummary(1L, 10L, LeaveType.UNPAID,
                                LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 4), false, LeaveStatus.APPROVED),
                        new LeaveRequestSummary(2L, 10L, LeaveType.ANNUAL,
                                LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 5), false, LeaveStatus.APPROVED)
                ));

        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void salaryStructurePayrollGenerationRbacKafkaAndInternalEndpoints() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");
        String aliceToken = registerToken("alice-token", 10L, "alice", "ROLE_EMPLOYEE");
        String bobToken = registerToken("bob-token", 11L, "bob", "ROLE_EMPLOYEE");

        // Spoofed legacy gateway headers without Bearer token are rejected
        mockMvc.perform(get("/payroll/payslips")
                        .header("X-User-Id", "1")
                        .header("X-Username", "admin")
                        .header("X-User-Role", "ROLE_ADMIN"))
                .andExpect(status().isUnauthorized());

        // Non-admin blocked from setting salary structure
        mockMvc.perform(put("/employees/10/salary-structure")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "baseSalary", 5000.00,
                                "effectiveFrom", "2025-01-01"))))
                .andExpect(status().isForbidden());

        // Admin configures salary structures
        mockMvc.perform(put("/employees/10/salary-structure")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "baseSalary", 5000.00,
                                "hra", 1000.00,
                                "allowances", 500.00,
                                "standardDeductions", 200.00,
                                "taxRatePercent", 10.00,
                                "overtimeHourlyRate", 50.00,
                                "effectiveFrom", "2025-01-01"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseSalary").value(5000.0))
                .andExpect(jsonPath("$.employeeName").value("Alice Full"));

        mockMvc.perform(put("/employees/11/salary-structure")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "baseSalary", 4000.00,
                                "hra", 1000.00,
                                "allowances", 1000.00,
                                "standardDeductions", 200.00,
                                "taxRatePercent", 10.00,
                                "overtimeHourlyRate", 0.00,
                                "effectiveFrom", "2026-11-16"))))
                .andExpect(status().isOk());

        // Employee can view own salary structure, blocked from another's
        mockMvc.perform(get("/employees/10/salary-structure")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseSalary").value(5000.0));

        mockMvc.perform(get("/employees/11/salary-structure")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Non-admin blocked from generating payroll
        mockMvc.perform(post("/payroll/employees/10")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isForbidden());

        // Admin generates payroll for Alice -> publishes Kafka payslip.generated
        MvcResult alicePayslipRes = mockMvc.perform(post("/payroll/employees/10")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(10))
                .andExpect(jsonPath("$.overtimePay").value(100.0))
                .andExpect(jsonPath("$.grossPay").value(6600.0))
                .andExpect(jsonPath("$.unpaidDeduction").value(650.0))
                .andExpect(jsonPath("$.taxAmount").value(595.0))
                .andExpect(jsonPath("$.netPay").value(5155.0))
                .andReturn();
        long alicePayslipId = objectMapper.readTree(alicePayslipRes.getResponse().getContentAsString()).get("id").asLong();

        verify(kafkaTemplate, atLeastOnce()).send(eq("payslip.generated"), eq(String.valueOf(alicePayslipId)),
                argThat(payload -> payload instanceof PayslipGeneratedEvent event
                        && event.getPayslipId().equals(alicePayslipId)
                        && "alice@example.com".equals(event.getEmployeeEmail())));

        // Regeneration updates existing payslip cleanly
        mockMvc.perform(post("/payroll/employees/10")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(alicePayslipId));

        // Admin generates prorated payroll for mid-month hire Bob
        mockMvc.perform(post("/payroll/employees/11")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activeWorkingDays").value(10))
                .andExpect(jsonPath("$.proratedBaseSalary").value(2000.0))
                .andExpect(jsonPath("$.grossPay").value(3000.0))
                .andExpect(jsonPath("$.netPay").value(2600.0));

        // Admin lists all payslips; employee views own only
        mockMvc.perform(get("/payroll/payslips")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(get("/payroll/employees/10?year=2026&month=11")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].netPay").value(5155.0));

        mockMvc.perform(get("/payroll/employees/10")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Internal endpoints for employee-service
        String internalToken = registerToken("internal-token", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE");

        mockMvc.perform(get("/internal/payroll/payslips/exists/employee/10"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/payroll/payslips/exists/employee/10")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/payroll/payslips/exists/employee/10")
                        .header("Authorization", "Bearer " + internalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));

        // Kafka employee.deleted listener removes salary structure asynchronously
        employeeDeletedKafkaListener.handleEmployeeDeleted(new EmployeeDeletedEvent(11L, Instant.now()));

        mockMvc.perform(get("/employees/11/salary-structure")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void monthlyBulkPayrollGenerationSkipsIneligibleAndGeneratesEligible() throws Exception {
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");
        String aliceToken = registerToken("alice-token", 10L, "alice", "ROLE_EMPLOYEE");

        EmployeeSummary futureHire = new EmployeeSummary(
                12L, "EMP-00012", "charlie", "Charlie Future", "charlie@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2026, 12, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);
        EmployeeSummary noSalary = new EmployeeSummary(
                13L, "EMP-00013", "dana", "Dana NoSalary", "dana@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2025, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);

        when(employeeServiceClient.findById(12L)).thenReturn(Optional.of(futureHire));
        when(employeeServiceClient.findAllEmployees()).thenReturn(List.of(alice, bob, futureHire, noSalary));

        for (long empId : List.of(10L, 11L, 12L)) {
            mockMvc.perform(put("/employees/" + empId + "/salary-structure")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "baseSalary", 5000.00,
                                    "hra", 1000.00,
                                    "allowances", 500.00,
                                    "standardDeductions", 200.00,
                                    "taxRatePercent", 10.00,
                                    "overtimeHourlyRate", 50.00,
                                    "effectiveFrom", "2025-01-01"))))
                    .andExpect(status().isOk());
        }

        // Non-admin blocked from bulk generation
        mockMvc.perform(post("/payroll/generate")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isForbidden());

        // Admin runs bulk monthly payroll generation
        mockMvc.perform(post("/payroll/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("year", 2026, "month", 11))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.year").value(2026))
                .andExpect(jsonPath("$.month").value(11))
                .andExpect(jsonPath("$.generatedCount").value(2))
                .andExpect(jsonPath("$.skippedCount").value(2))
                .andExpect(jsonPath("$.payslips.length()").value(2))
                .andExpect(jsonPath("$.skipped.length()").value(2));

        verify(kafkaTemplate, atLeastOnce()).send(eq("payslip.generated"), anyString(), any(PayslipGeneratedEvent.class));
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
