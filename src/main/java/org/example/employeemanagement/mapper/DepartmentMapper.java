package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.DepartmentDto;
import org.example.employeemanagement.entity.Department;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface DepartmentMapper {

    @Mapping(target = "department_id", source = "id")
    @Mapping(target = "employeeCount", ignore = true)
    DepartmentDto toDto(Department department);

    @Mapping(target = "department_id", source = "department.id")
    @Mapping(target = "employeeCount", source = "employeeCount")
    DepartmentDto toDto(Department department, Long employeeCount);
}
