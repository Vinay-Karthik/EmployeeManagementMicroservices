package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.AttendanceDto;
import org.example.employeemanagement.entity.Attendance;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface AttendanceMapper {

    @Mapping(target = "attendance_id", source = "id")
    @Mapping(target = "employeeId", source = "employee.id")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "employeeEmail", source = "employee.email")
    @Mapping(target = "departmentId", source = "employee.department.id")
    @Mapping(target = "departmentName", source = "employee.department.name")
    @Mapping(target = "departmentCode", source = "employee.department.code")
    AttendanceDto toDto(Attendance attendance);
}
