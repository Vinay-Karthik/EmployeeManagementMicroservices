package org.example.leave.mapper;

import org.example.leave.dto.EmployeeSummary;
import org.example.leave.dto.LeaveBalanceDto;
import org.example.leave.dto.LeaveRequestDto;
import org.example.leave.entity.LeaveBalance;
import org.example.leave.entity.LeaveRequest;
import org.example.leave.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface LeaveMapper {

    @Mapping(target = "remainingDays", expression = "java(balance.getRemainingDays())")
    LeaveBalanceDto toBalanceDto(LeaveBalance balance);

    @Mapping(target = "id", source = "request.id")
    @Mapping(target = "employeeId", source = "request.employeeId")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "departmentId", source = "employee.departmentId")
    @Mapping(target = "departmentName", source = "employee.departmentName")
    @Mapping(target = "approverId", expression = "java(resolveApproverId(request))")
    @Mapping(target = "approverName", expression = "java(resolveApproverName(request, approverEmp))")
    @Mapping(target = "approverRole", expression = "java(resolveApproverRole(request, approverEmp))")
    LeaveRequestDto toRequestDto(
            LeaveRequest request,
            EmployeeSummary employee,
            EmployeeSummary approverEmp);

    default Long resolveApproverId(LeaveRequest request) {
        if (request.getApproverAdminId() != null) {
            return request.getApproverAdminId();
        }
        return request.getApproverId();
    }

    default String resolveApproverName(LeaveRequest request, EmployeeSummary approverEmp) {
        if (request.getApproverName() != null && !request.getApproverName().isBlank()) {
            return request.getApproverName();
        }
        if (approverEmp != null) {
            return approverEmp.name();
        }
        if (request.getApproverAdminId() != null) {
            return "Admin #" + request.getApproverAdminId();
        }
        return null;
    }

    default String resolveApproverRole(LeaveRequest request, EmployeeSummary approverEmp) {
        if (request.getApproverAdminId() != null) {
            return Role.ROLE_ADMIN.name();
        }
        if (approverEmp != null) {
            Role role = approverEmp.role();
            if (role != null) {
                return role.name();
            }
            return Role.ROLE_EMPLOYEE.name();
        }
        return null;
    }
}
