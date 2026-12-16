package org.example.attendance;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.attendance.client.EmployeeServiceFeignClient;
import org.example.attendance.client.LeaveServiceFeignClient;
import org.example.attendance.dto.EmployeeSummary;
import org.example.attendance.entity.AttendanceStatus;
import org.example.attendance.entity.EmploymentStatus;
import org.example.attendance.entity.Holiday;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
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
    private EmployeeServiceFeignClient employeeServiceFeignClient;

    @MockitoBean
    private LeaveServiceFeignClient leaveServiceFeignClient;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private EmployeeSummary aliceSummary;

    @BeforeEach
    void setUp() {
        attendanceRepository.deleteAll();
        holidayRepository.deleteAll();
        aliceSummary = new EmployeeSummary(
                10L, "EMP-00010", "alice", "Alice Smith", "alice@example.com",
                true, EmploymentStatus.ACTIVE, LocalDate.of(2024, 1, 1), null,
                1L, "Engineering", "ENG", Role.ROLE_EMPLOYEE);
        when(employeeServiceFeignClient.findById(10L)).thenReturn(aliceSummary);
        when(employeeServiceFeignClient.findByIds(anyList())).thenReturn(List.of(aliceSummary));
        when(employeeServiceFeignClient.findActiveEmployeesOnDate(anyString())).thenReturn(List.of(aliceSummary));
        when(leaveServiceFeignClient.findApprovedLeaveEmployeeIdsOnDate(anyString())).thenReturn(Set.of());
    }

    @Test
    void checkInCheckOutAndEmployeeAccessControl() throws Exception {
        String aliceToken = registerToken("alice-token", 10L, "alice", "ROLE_EMPLOYEE");
        String bobToken = registerToken("bob-token", 99L, "bob", "ROLE_EMPLOYEE");

        // Spoofed legacy gateway headers without Bearer token are rejected
        mockMvc.perform(post("/attendance/check-in")
                        .header("X-User-Id", "10")
                        .header("X-Username", "alice")
                        .header("X-User-Role", "ROLE_EMPLOYEE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "date", "2025-03-10",
                                "checkIn", "09:15:00"))))
                .andExpect(status().isUnauthorized());

        // Seed holiday internally for internal holiday checks
        holidayRepository.save(Holiday.builder()
                .holidayDate(LocalDate.of(2025, 3, 17))
                .name("Founders Day")
                .paid(true)
                .build());

        // Employee checks in late (09:15) and checks out (18:00 -> 525 mins -> 45 mins OT)
        mockMvc.perform(post("/attendance/check-in")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "date", "2025-03-10",
                                "checkIn", "09:15:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.employeeName").value("Alice Smith"));

        mockMvc.perform(post("/attendance/check-out")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "date", "2025-03-10",
                                "checkOut", "18:00:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(525))
                .andExpect(jsonPath("$.overtimeMinutes").value(45));

        // Another employee cannot read Alice's attendance
        mockMvc.perform(get("/attendance/employee/10")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Alice can read her attendance records
        mockMvc.perform(get("/attendance/employee/10")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("LATE"))
                .andExpect(jsonPath("$.content[0].workMinutes").value(525))
                .andExpect(jsonPath("$.content[0].overtimeMinutes").value(45));
    }

    @Test
    void internalLeaveSyncAndRemovalWorks() throws Exception {
        String internalToken = registerToken("internal-token", null, "service-account-ems-internal-service", "ROLE_INTERNAL_SERVICE");
        String adminToken = registerToken("admin-token", 1L, "admin", "ROLE_ADMIN");

        mockMvc.perform(get("/internal/attendance/exists/employee/10"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/attendance/exists/employee/10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/internal/attendance/sync-leave")
                        .header("Authorization", "Bearer " + internalToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", 10L,
                                "leaveType", "ANNUAL",
                                "halfDay", false,
                                "workingDates", List.of("2025-04-01", "2025-04-02")))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/attendance/exists/employee/10")
                        .header("Authorization", "Bearer " + internalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));

        mockMvc.perform(get("/internal/attendance/records")
                        .header("Authorization", "Bearer " + internalToken)
                        .param("employeeId", "10")
                        .param("from", "2025-04-01")
                        .param("to", "2025-04-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("ON_LEAVE"));

        mockMvc.perform(delete("/internal/attendance/sync-leave")
                        .header("Authorization", "Bearer " + internalToken)
                        .param("employeeId", "10")
                        .param("startDate", "2025-04-01")
                        .param("endDate", "2025-04-02"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/attendance/exists/employee/10")
                        .header("Authorization", "Bearer " + internalToken))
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
