package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.PayslipDto;
import org.example.employeemanagement.dto.SalaryStructureDto;
import org.example.employeemanagement.entity.Payslip;
import org.example.employeemanagement.entity.SalaryStructure;
import org.example.employeemanagement.gateway.EmployeeSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PayrollMapper {

    @Mapping(target = "id", source = "salaryStructure.id")
    @Mapping(target = "employeeId", source = "salaryStructure.employeeId")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    SalaryStructureDto toSalaryStructureDto(SalaryStructure salaryStructure, EmployeeSummary employee);

    @Mapping(target = "id", source = "payslip.id")
    @Mapping(target = "year", source = "payslip.payYear")
    @Mapping(target = "month", source = "payslip.payMonth")
    @Mapping(target = "employeeId", source = "payslip.employeeId")
    @Mapping(target = "employeeCode", source = "employee.employeeCode")
    @Mapping(target = "employeeName", source = "employee.name")
    @Mapping(target = "departmentName", source = "employee.departmentName")
    PayslipDto toPayslipDto(Payslip payslip, EmployeeSummary employee);
}
