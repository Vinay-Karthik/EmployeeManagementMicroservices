package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.LeaveBalanceDto;
import org.example.employeemanagement.dto.LeavePolicyDto;
import org.example.employeemanagement.dto.LeaveRequestDto;
import org.example.employeemanagement.entity.LeaveBalance;
import org.example.employeemanagement.entity.LeavePolicy;
import org.example.employeemanagement.entity.LeaveRequest;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.gateway.AdminSummary;
import org.example.employeemanagement.gateway.EmployeeSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface LeaveMapper {

    LeavePolicyDto toPolicyDto(LeavePolicy policy);

    @Mapping(target = "remainingDays", expression = "java(balance.getRemainingDays())")
    LeaveBalanceDto toBalanceDto(LeaveBalance balance);

    @Mapping(target = "id", source = "request.id")
    @Mapping(target = "employeeId", source = "request.employeeId")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "departmentId", source = "employee.departmentId")
    @Mapping(target = "departmentName", source = "employee.departmentName")
    @Mapping(target = "approverId", expression = "java(resolveApproverId(request))")
    @Mapping(target = "approverName", expression = "java(resolveApproverName(approverEmp, approverAdmin))")
    @Mapping(target = "approverRole", expression = "java(resolveApproverRole(approverEmp, approverAdmin))")
    LeaveRequestDto toRequestDto(
            LeaveRequest request,
            EmployeeSummary employee,
            EmployeeSummary approverEmp,
            AdminSummary approverAdmin);

    default Long resolveApproverId(LeaveRequest request) {
        if (request.getApproverAdminId() != null) {
            return request.getApproverAdminId();
        }
        return request.getApproverId();
    }

    default String resolveApproverName(EmployeeSummary approverEmp, AdminSummary approverAdmin) {
        if (approverAdmin != null) {
            return approverAdmin.name();
        }
        if (approverEmp != null) {
            return approverEmp.name();
        }
        return null;
    }

    default String resolveApproverRole(EmployeeSummary approverEmp, AdminSummary approverAdmin) {
        if (approverAdmin != null) {
            return approverAdmin.role().name();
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
