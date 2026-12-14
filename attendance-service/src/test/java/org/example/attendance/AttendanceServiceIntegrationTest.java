package org.example.attendance;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.attendance.client.EmployeeServiceClient;
import org.example.attendance.client.LeaveServiceClient;
import org.example.attendance.dto.EmployeeSummary;
import org.example.attendance.entity.AttendanceStatus;
import org.example.attendance.entity.EmploymentStatus;
import org.example.attendance.entity.Role;
import org.example.attendance.event.LeaveDecisionEvent;
import org.example.attendance.event.LeaveDecisionKafkaListener;
import org.example.attendance.repository.AttendanceRepository;
import org.example.attendance.repository.HolidayRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AttendanceServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private HolidayRepository holidayRepository;

    @Autowired
    private LeaveDecisionKafkaListener leaveDecisionKafkaListener;

    @Autowired
    private RecordMessageConverter recordMessageConverter;

    @MockitoBean
    private EmployeeServiceClient employeeServiceClient;

    @MockitoBean
    private LeaveServiceClient leaveServiceClient;

    private EmployeeSummary aliceSummary;

    @BeforeEach
    void setUp() {
        attendanceRepository.deleteAll();
        holidayRepository.deleteAll();
        aliceSummary = new EmployeeSummary(
                10L, "EMP-00010", "alice", "Alice Smith", "alice@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2024, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);
        when(employeeServiceClient.findById(10L)).thenReturn(Optional.of(aliceSummary));
        when(employeeServiceClient.findByIds(anyCollection())).thenReturn(Map.of(10L, aliceSummary));
        when(employeeServiceClient.findActiveEmployeesOnDate(any())).thenReturn(List.of(aliceSummary));
        when(leaveServiceClient.findApprovedLeaveEmployeeIdsOnDate(any())).thenReturn(Set.of());
    }

    @Test
    void checkInCheckOutHolidayAndMonthlySummary() throws Exception {
        // Admin creates holiday
        mockMvc.perform(post("/holidays")
                        .header("X-User-Id", "1")
                        .header("X-Username", "admin")
                        .header("X-User-Role", "ROLE_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", "2025-03-17",
                                "name", "Founders Day",
                                "paid", true))))
                .andExpect(status().isCreated());

        // Employee checks in late (09:15) and checks out (18:00 -> 525 mins -> 45 mins OT)
        mockMvc.perform(post("/attendance/check-in")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "date", "2025-03-10",
                                "checkIn", "09:15:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.employeeName").value("Alice Smith"));

        mockMvc.perform(post("/attendance/check-out")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "date", "2025-03-10",
                                "checkOut", "18:00:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(525))
                .andExpect(jsonPath("$.overtimeMinutes").value(45));

        // Another employee cannot read Alice's summary
        mockMvc.perform(get("/attendance/employee/10/summary")
                        .param("year", "2025")
                        .param("month", "3")
                        .header("X-User-Id", "99")
                        .header("X-Username", "bob")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isForbidden());

        // Alice can read her summary
        mockMvc.perform(get("/attendance/employee/10/summary")
                        .param("year", "2025")
                        .param("month", "3")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateDays").value(1))
                .andExpect(jsonPath("$.totalWorkMinutes").value(525))
                .andExpect(jsonPath("$.totalOvertimeMinutes").value(45));
    }

    @Test
    void internalLeaveSyncAndRemovalWorks() throws Exception {
        mockMvc.perform(post("/internal/attendance/sync-leave")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "leaveType", "ANNUAL",
                                "halfDay", false,
                                "workingDates", List.of("2025-04-01", "2025-04-02")))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/attendance/exists/employee/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));

        mockMvc.perform(get("/internal/attendance/records")
                        .param("employeeId", "10")
                        .param("from", "2025-04-01")
                        .param("to", "2025-04-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("ON_LEAVE"));

        mockMvc.perform(delete("/internal/attendance/sync-leave")
                        .param("employeeId", "10")
                        .param("startDate", "2025-04-01")
                        .param("endDate", "2025-04-02"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/attendance/exists/employee/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(false));
    }

    @Test
    void leaveDecisionKafkaListenerSyncsAndRemovesLeaveAttendance() throws Exception {
        String approvedJson = """
                {
                  "leaveRequestId": 55,
                  "employeeId": 10,
                  "employeeName": "Alice Smith",
                  "employeeEmail": "alice@example.com",
                  "leaveType": "ANNUAL",
                  "startDate": "2025-06-02",
                  "endDate": "2025-06-03",
                  "halfDay": false,
                  "workingDates": ["2025-06-02", "2025-06-03"],
                  "totalDays": 2.00,
                  "status": "APPROVED",
                  "approverName": "System Admin"
                }
                """;
        org.springframework.messaging.Message<?> message = recordMessageConverter.toMessage(
                new ConsumerRecord<>("leave.decision", 0, 0L, "55", approvedJson),
                null,
                null,
                LeaveDecisionEvent.class);
        assertThat(message).isNotNull();
        assertThat(message.getPayload()).isInstanceOf(LeaveDecisionEvent.class);

        LeaveDecisionEvent approvedEvent = (LeaveDecisionEvent) message.getPayload();
        leaveDecisionKafkaListener.handleLeaveDecision(approvedEvent);
        // Idempotent replay
        leaveDecisionKafkaListener.handleLeaveDecision(approvedEvent);

        var synced = attendanceRepository.findByEmployeeIdAndDateBetween(
                10L, LocalDate.of(2025, 6, 2), LocalDate.of(2025, 6, 3));
        assertThat(synced).hasSize(2);
        assertThat(synced).allMatch(a -> a.getStatus() == AttendanceStatus.ON_LEAVE);

        LeaveDecisionEvent cancelledEvent = LeaveDecisionEvent.builder()
                .leaveRequestId(55L)
                .employeeId(10L)
                .leaveType("ANNUAL")
                .startDate(LocalDate.of(2025, 6, 2))
                .endDate(LocalDate.of(2025, 6, 3))
                .status("CANCELLED")
                .build();
        leaveDecisionKafkaListener.handleLeaveDecision(cancelledEvent);

        assertThat(attendanceRepository.findByEmployeeIdAndDateBetween(
                10L, LocalDate.of(2025, 6, 2), LocalDate.of(2025, 6, 3))).isEmpty();
    }
}
