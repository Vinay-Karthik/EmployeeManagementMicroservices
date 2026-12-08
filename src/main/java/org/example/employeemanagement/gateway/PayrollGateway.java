package org.example.employeemanagement.gateway;

public interface PayrollGateway {

    boolean existsPayslipByEmployeeId(Long employeeId);

    void deleteSalaryStructureByEmployeeId(Long employeeId);
}
