package org.example.employeemanagement.security;

import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeUserDetailsTest {

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private EmployeeUserDetailsService userDetailsService;

    @Test
    void wrapsAdminAndEmployeeAsUserDetailsPrincipal() {
        Admin admin = Admin.builder()
                .id(7L)
                .username("alice")
                .name("Alice Admin")
                .email("alice@example.com")
                .password("encoded-pass")
                .role(Role.ROLE_ADMIN)
                .enabled(false)
                .build();

        EmployeeUserDetails adminDetails = new EmployeeUserDetails(admin);

        assertSame(admin, adminDetails.getAdmin());
        assertNull(adminDetails.getEmployee());
        assertTrue(adminDetails.isAdmin());
        assertEquals(7L, adminDetails.getId());
        assertEquals("alice", adminDetails.getUsername());
        assertEquals("encoded-pass", adminDetails.getPassword());
        assertEquals(Role.ROLE_ADMIN, adminDetails.getRole());
        assertFalse(adminDetails.isEnabled());
        assertTrue(adminDetails.isAccountNonExpired());
        assertTrue(adminDetails.isAccountNonLocked());
        assertTrue(adminDetails.isCredentialsNonExpired());
        assertEquals(1, adminDetails.getAuthorities().size());
        assertEquals("ROLE_ADMIN", adminDetails.getAuthorities().iterator().next().getAuthority());

        Employee employee = Employee.builder()
                .id(12L)
                .username("bob")
                .password("emp-pass")
                .role(Role.ROLE_EMPLOYEE)
                .enabled(true)
                .build();

        EmployeeUserDetails empDetails = new EmployeeUserDetails(employee);
        assertSame(employee, empDetails.getEmployee());
        assertNull(empDetails.getAdmin());
        assertFalse(empDetails.isAdmin());
        assertEquals(Role.ROLE_EMPLOYEE, empDetails.getRole());
    }

    @Test
    void userDetailsServiceLoadsAdminOrEmployeeAndThrowsWhenMissing() {
        Admin admin = Admin.builder()
                .id(3L)
                .username("superadmin")
                .password("pw-admin")
                .role(Role.ROLE_ADMIN)
                .enabled(true)
                .build();

        Employee employee = Employee.builder()
                .id(12L)
                .username("bob")
                .password("pw")
                .role(Role.ROLE_EMPLOYEE)
                .enabled(true)
                .build();

        when(adminRepository.findByUsername("superadmin")).thenReturn(Optional.of(admin));
        when(employeeRepository.findByUsername("bob")).thenReturn(Optional.of(employee));
        when(adminRepository.findByUsername("missing")).thenReturn(Optional.empty());
        when(employeeRepository.findByUsername("missing")).thenReturn(Optional.empty());

        UserDetails loadedAdmin = userDetailsService.loadEmployeeUserByUsername("superadmin", "ROLE_ADMIN");
        EmployeeUserDetails typedAdmin = assertInstanceOf(EmployeeUserDetails.class, loadedAdmin);
        assertEquals(3L, typedAdmin.getId());
        assertTrue(typedAdmin.isAdmin());

        UserDetails loadedEmployee = userDetailsService.loadEmployeeUserByUsername("bob", "ROLE_EMPLOYEE");
        EmployeeUserDetails typedEmp = assertInstanceOf(EmployeeUserDetails.class, loadedEmployee);
        assertEquals(12L, typedEmp.getId());
        assertFalse(typedEmp.isAdmin());
        assertEquals(Role.ROLE_EMPLOYEE, typedEmp.getRole());

        assertThrows(UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("missing"));
    }
}
