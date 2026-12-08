package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.gateway.PayrollGateway;
import org.example.employeemanagement.repository.PayslipRepository;
import org.example.employeemanagement.repository.SalaryStructureRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional
public class LocalPayrollGateway implements PayrollGateway {

    private final PayslipRepository payslipRepository;
    private final SalaryStructureRepository salaryStructureRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean existsPayslipByEmployeeId(Long employeeId) {
        return payslipRepository.existsByEmployeeId(employeeId);
    }

    @Override
    public void deleteSalaryStructureByEmployeeId(Long employeeId) {
        salaryStructureRepository.deleteByEmployeeId(employeeId);
    }
}
