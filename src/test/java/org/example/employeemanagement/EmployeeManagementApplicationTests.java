package org.example.employeemanagement;

import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class EmployeeManagementApplicationTests {

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Test
    void contextLoadsAndCreatesDefaultAdminOnStartup() {
        assertTrue(adminRepository.existsByUsername("admin"));
        assertEquals(Role.ROLE_ADMIN, adminRepository.findByUsername("admin").orElseThrow().getRole());
        assertFalse(employeeRepository.existsByUsername("admin"));
    }
}
