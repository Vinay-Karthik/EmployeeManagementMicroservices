package org.example.employee.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class EmployeeLifecycleCheckClient {

    private final RestClient attendanceClient;
    private final boolean attendanceEnabled;
    private final RestClient leaveClient;
    private final boolean leaveEnabled;
    private final RestClient payrollClient;
    private final boolean payrollEnabled;

    public EmployeeLifecycleCheckClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.attendance-service.base-url:http://attendance-service}") String attendanceUrl,
            @Value("${clients.attendance-service.enabled:false}") boolean attendanceEnabled,
            @Value("${clients.leave-service.base-url:http://leave-service}") String leaveUrl,
            @Value("${clients.leave-service.enabled:false}") boolean leaveEnabled,
            @Value("${clients.payroll-service.base-url:http://payroll-service}") String payrollUrl,
            @Value("${clients.payroll-service.enabled:false}") boolean payrollEnabled) {
        this.attendanceClient = restClientBuilder.baseUrl(attendanceUrl).build();
        this.attendanceEnabled = attendanceEnabled;
        this.leaveClient = restClientBuilder.baseUrl(leaveUrl).build();
        this.leaveEnabled = leaveEnabled;
        this.payrollClient = restClientBuilder.baseUrl(payrollUrl).build();
        this.payrollEnabled = payrollEnabled;
    }

    public boolean hasAttendanceRecords(Long employeeId) {
        if (!attendanceEnabled) {
            return false;
        }
        return queryExists(attendanceClient, "/internal/attendance/exists/employee/{id}", employeeId);
    }

    public boolean hasLeaveRequests(Long employeeId) {
        if (!leaveEnabled) {
            return false;
        }
        return queryExists(leaveClient, "/internal/leaves/exists/employee/{id}", employeeId);
    }

    public boolean hasPayslips(Long employeeId) {
        if (!payrollEnabled) {
            return false;
        }
        return queryExists(payrollClient, "/internal/payroll/payslips/exists/employee/{id}", employeeId);
    }

    public void deleteLeaveBalances(Long employeeId) {
        if (!leaveEnabled) {
            return;
        }
        leaveClient.delete()
                .uri("/internal/leaves/balances/employee/{id}", employeeId)
                .retrieve()
                .toBodilessEntity();
    }

    public void deleteSalaryStructure(Long employeeId) {
        if (!payrollEnabled) {
            return;
        }
        payrollClient.delete()
                .uri("/internal/payroll/salary-structures/employee/{id}", employeeId)
                .retrieve()
                .toBodilessEntity();
    }

    private boolean queryExists(RestClient client, String uriTemplate, Long employeeId) {
        Map<String, Boolean> body = client.get()
                .uri(uriTemplate, employeeId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return body != null && Boolean.TRUE.equals(body.get("exists"));
    }
}
