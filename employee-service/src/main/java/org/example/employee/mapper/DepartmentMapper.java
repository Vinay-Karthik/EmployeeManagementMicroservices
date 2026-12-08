package org.example.employee.mapper;

import org.example.employee.dto.DepartmentDto;
import org.example.employee.entity.Department;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DepartmentMapper {

    @Mapping(target = "department_id", source = "id")
    @Mapping(target = "employeeCount", ignore = true)
    DepartmentDto toDto(Department department);

    @Mapping(target = "department_id", source = "department.id")
    @Mapping(target = "employeeCount", source = "employeeCount")
    DepartmentDto toDto(Department department, Long employeeCount);
}
