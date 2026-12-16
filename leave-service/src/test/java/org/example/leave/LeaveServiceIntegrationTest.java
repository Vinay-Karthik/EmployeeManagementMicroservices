package org.example.leave;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.leave.client.AttendanceHolidayClient;
import org.example.leave.client.EmployeeServiceClient;
import org.example.leave.dto.EmployeeSummary;
import org.example.leave.entity.EmploymentStatus;
import org.example.leave.entity.LeaveBalance;
import org.example.leave.entity.LeaveStatus;
import org.example.leave.entity.LeaveType;
import org.example.leave.entity.Role;
import org.example.leave.event.EmployeeDeletedEvent;
import org.example.leave.event.EmployeeDeletedKafkaListener;
import org.example.leave.event.LeaveDecisionEvent;
import org.example.leave.repository.LeaveBalanceRepository;
import org.example.leave.repository.LeaveRequestRepository;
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

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
class LeaveServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private LeaveBalanceRepository leaveBalanceRepository;

    @Autowired
    private EmployeeDeletedKafkaListener employeeDeletedKafkaListener;

    @MockitoBean
    private EmployeeServiceClient employeeServiceClient;

    @MockitoBean
    private AttendanceHolidayClient attendanceHolidayClient;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private EmployeeSummary aliceSummary;

    @BeforeEach
    void setUp() {
        leaveRequestRepository.deleteAll();
        leaveBalanceRepository.deleteAll();

        aliceSummary = new EmployeeSummary(
                10L, "EMP-00010", "alice", "Alice Smith", "alice@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2024, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);

        when(employeeServiceClient.findById(10L)).thenReturn(Optional.of(aliceSummary));
        when(employeeServiceClient.findByIds(anyCollection())).thenReturn(Map.of(10L, aliceSummary));
        when(employeeServiceClient.findAllEmployees()).thenReturn(List.of(aliceSummary));
        when(attendanceHolidayClient.findHolidayDatesBetween(any(), any())).thenReturn(Set.of());
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void applyApproveAndInternalEndpointsWork() throws Exception {
        String aliceToken = registerToken("alice-token", 10L, "alice", "ROLE_EMPLOYEE");
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        // Spoofed legacy gateway headers without Bearer token are rejected
        mockMvc.perform(get("/leaves/my")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isUnauthorized());

        LocalDate nextMonday = LocalDate.now().plusMonths(1).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate nextTuesday = nextMonday.plusDays(1);
        if (nextMonday.getYear() != nextTuesday.getYear()) {
            nextMonday = nextMonday.plusWeeks(1);
            nextTuesday = nextMonday.plusDays(1);
        }
        LocalDate finalStart = nextMonday;
        LocalDate finalEnd = nextTuesday;

        // Employee applies for 2 future working days
        MvcResult applyRes = mockMvc.perform(post("/leaves")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", finalStart.toString(),
                                "endDate", finalEnd.toString(),
                                "halfDay", false,
                                "reason", "Family trip"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalDays").value(2.00))
                .andReturn();

        Long requestId = objectMapper.readTree(applyRes.getResponse().getContentAsString()).get("id").asLong();

        // Employee can check own balances and requests
        mockMvc.perform(get("/leaves/balances/10")
                        .param("year", String.valueOf(finalStart.getYear()))
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances.length()").value(5));

        mockMvc.perform(get("/leaves/my")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(requestId));

        // Employee blocked from approving own leave
        mockMvc.perform(patch("/leaves/" + requestId + "/approve")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));

        // Admin approves leave -> publishes enriched Kafka leave.decision event
        mockMvc.perform(patch("/leaves/" + requestId + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approverName").value("System Admin"));

        verify(kafkaTemplate).send(eq("leave.decision"), eq(String.valueOf(requestId)),
                argThat(payload -> payload instanceof LeaveDecisionEvent event
                        && event.getLeaveRequestId().equals(requestId)
                        && event.getStatus() == LeaveStatus.APPROVED
                        && !event.isHalfDay()
                        && List.of(finalStart, finalEnd).equals(event.getWorkingDates())
                        && "alice@example.com".equals(event.getEmployeeEmail())));

        // Internal endpoints for attendance-service and payroll-service
        String internalToken = registerToken("internal-token", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE");

        mockMvc.perform(get("/internal/leaves/unpaid-types"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/leaves/unpaid-types")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/leaves/approved-employee-ids")
                        .header("Authorization", "Bearer " + internalToken)
                        .param("date", finalStart.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(10));

        mockMvc.perform(get("/internal/leaves/unpaid-types")
                        .header("Authorization", "Bearer " + internalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("UNPAID"));

        mockMvc.perform(get("/internal/leaves/approved-overlapping")
                        .header("Authorization", "Bearer " + internalToken)
                        .param("startDate", finalStart.minusDays(1).toString())
                        .param("endDate", finalEnd.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(requestId));
    }

    @Test
    void employeeDeletedListenerRemovesLeaveBalancesIdempotently() {
        leaveBalanceRepository.save(LeaveBalance.builder()
                .employeeId(10L)
                .leaveType(LeaveType.ANNUAL)
                .leaveYear(2025)
                .allocatedDays(BigDecimal.valueOf(20).setScale(2))
                .usedDays(BigDecimal.ZERO.setScale(2))
                .pendingDays(BigDecimal.ZERO.setScale(2))
                .build());

        employeeDeletedKafkaListener.handleEmployeeDeleted(new EmployeeDeletedEvent(10L, Instant.now()));
        assertThat(leaveBalanceRepository.findByEmployeeIdAndLeaveYearOrderByLeaveTypeAsc(10L, 2025)).isEmpty();

        employeeDeletedKafkaListener.handleEmployeeDeleted(new EmployeeDeletedEvent(10L, Instant.now()));
        assertThat(leaveBalanceRepository.findByEmployeeIdAndLeaveYearOrderByLeaveTypeAsc(10L, 2025)).isEmpty();
    }

    @Test
    void malformedDateReturnsClearBadRequestMessageAndTraceId() throws Exception {
        String aliceToken = registerToken("alice-token", 10L, "alice", "ROLE_EMPLOYEE");

        mockMvc.perform(post("/leaves")
                        .header("Authorization", "Bearer " + aliceToken)
                        .header("X-Correlation-Id", "corr-bad-date")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeId": 10,
                                  "leaveType": "ANNUAL",
                                  "startDate": "2026-12-01",
                                  "endDate": "2026-12-5",
                                  "halfDay": false,
                                  "reason": "Personal time off"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value '2026-12-5' for field 'endDate' (expected LocalDate; use yyyy-MM-dd for dates)"))
                .andExpect(jsonPath("$.correlationId").value("corr-bad-date"));
    }

    private String registerToken(String token, Long uid, String username, String role) {
        var builder = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("kc-" + username)
                .claim("preferred_username", username)
                .claim("name", "admin".equals(username) ? "System Admin" : username)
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
