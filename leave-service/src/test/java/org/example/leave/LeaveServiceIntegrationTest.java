package org.example.leave;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.leave.client.AttendanceHolidayClient;
import org.example.leave.client.AuthAdminClient;
import org.example.leave.client.EmployeeServiceClient;
import org.example.leave.dto.AdminSummary;
import org.example.leave.dto.EmployeeSummary;
import org.example.leave.entity.EmploymentStatus;
import org.example.leave.entity.Role;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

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

    @MockitoBean
    private EmployeeServiceClient employeeServiceClient;

    @MockitoBean
    private AuthAdminClient authAdminClient;

    @MockitoBean
    private AttendanceHolidayClient attendanceHolidayClient;

    @MockitoBean
    private KafkaTemplate<String, LeaveDecisionEvent> kafkaTemplate;

    private EmployeeSummary aliceSummary;
    private AdminSummary adminSummary;

    @BeforeEach
    void setUp() {
        leaveRequestRepository.deleteAll();
        leaveBalanceRepository.deleteAll();

        aliceSummary = new EmployeeSummary(
                10L, "EMP-00010", "alice", "Alice Smith", "alice@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2024, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);
        adminSummary = new AdminSummary(1L, "admin", "System Admin", "admin@example.com", Role.ROLE_ADMIN);

        when(employeeServiceClient.findById(10L)).thenReturn(Optional.of(aliceSummary));
        when(employeeServiceClient.findByIds(anyCollection())).thenReturn(Map.of(10L, aliceSummary));
        when(employeeServiceClient.findAllEmployees()).thenReturn(List.of(aliceSummary));
        when(authAdminClient.findById(1L)).thenReturn(Optional.of(adminSummary));
        when(authAdminClient.findByIds(anyCollection())).thenReturn(Map.of(1L, adminSummary));
        when(attendanceHolidayClient.findHolidayDatesBetween(any(), any())).thenReturn(Set.of());
        when(kafkaTemplate.send(anyString(), anyString(), any(LeaveDecisionEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void applyApproveAndInternalEndpointsWork() throws Exception {
        // Seeded policies exist from Flyway V1
        mockMvc.perform(get("/leaves/policies")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        // Employee applies for 2 working days (Mon-Tue 2025-05-05..2025-05-06)
        MvcResult applyRes = mockMvc.perform(post("/leaves")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "ANNUAL",
                                "startDate", "2025-05-05",
                                "endDate", "2025-05-06",
                                "halfDay", false,
                                "reason", "Family trip"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalDays").value(2.00))
                .andReturn();

        Long requestId = objectMapper.readTree(applyRes.getResponse().getContentAsString()).get("id").asLong();

        // Employee blocked from approving own leave
        mockMvc.perform(patch("/leaves/" + requestId + "/approve")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only admins are allowed to perform this action"));

        // Admin approves leave -> syncs attendance & publishes Kafka leave.decision event
        mockMvc.perform(patch("/leaves/" + requestId + "/approve")
                        .header("X-User-Id", "1")
                        .header("X-Username", "admin")
                        .header("X-User-Role", "ROLE_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decisionNotes", "Approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approverName").value("System Admin"));

        verify(attendanceHolidayClient).syncApprovedLeave(eq(10L), any(), eq(false),
                eq(List.of(LocalDate.of(2025, 5, 5), LocalDate.of(2025, 5, 6))));
        verify(kafkaTemplate).send(eq("leave.decision"), eq(String.valueOf(requestId)),
                argThat(event -> event.getLeaveRequestId().equals(requestId)
                        && "alice@example.com".equals(event.getEmployeeEmail())));

        // Internal endpoints for attendance-service and payroll-service
        mockMvc.perform(get("/internal/leaves/approved-employee-ids").param("date", "2025-05-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(10));

        mockMvc.perform(get("/internal/leaves/unpaid-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("UNPAID"));

        mockMvc.perform(get("/internal/leaves/approved-overlapping")
                        .param("startDate", "2025-05-01")
                        .param("endDate", "2025-05-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(requestId));
    }
}
