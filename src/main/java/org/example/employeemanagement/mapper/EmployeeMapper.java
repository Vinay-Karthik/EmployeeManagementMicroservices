package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.EmployeeDto;
import org.example.employeemanagement.entity.Employee;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface EmployeeMapper {

    @Mapping(target = "employee_Id", source = "id")
    @Mapping(target = "departmentId", source = "department.id")
    @Mapping(target = "departmentName", source = "department.name")
    @Mapping(target = "departmentCode", source = "department.code")
    EmployeeDto toDto(Employee employee);
}
