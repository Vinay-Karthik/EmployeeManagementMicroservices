package org.example.attendance.mapper;

import org.example.attendance.dto.AttendanceDto;
import org.example.attendance.dto.EmployeeSummary;
import org.example.attendance.entity.Attendance;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AttendanceMapper {

    @Mapping(target = "attendance_id", source = "attendance.id")
    @Mapping(target = "employeeId", source = "attendance.employeeId")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "employeeEmail", source = "employee.email")
    @Mapping(target = "departmentId", source = "employee.departmentId")
    @Mapping(target = "departmentName", source = "employee.departmentName")
    @Mapping(target = "departmentCode", source = "employee.departmentCode")
    AttendanceDto toDto(Attendance attendance, EmployeeSummary employee);
}
