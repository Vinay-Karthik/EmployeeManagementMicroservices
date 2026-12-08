package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.PayslipDto;
import org.example.employeemanagement.dto.SalaryStructureDto;
import org.example.employeemanagement.entity.Payslip;
import org.example.employeemanagement.entity.SalaryStructure;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
@Mapper(componentModel = "spring")
public interface PayrollMapper {

    @Mapping(target = "employeeId", source = "employee.id")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    SalaryStructureDto toSalaryStructureDto(SalaryStructure salaryStructure);

    @Mapping(target = "year", source = "payYear")
    @Mapping(target = "month", source = "payMonth")
    @Mapping(target = "employeeId", source = "employee.id")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "departmentName", source = "employee.department.name")
    PayslipDto toPayslipDto(Payslip payslip);
}
