package org.example.employeemanagement.security;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmployeeUserDetailsService implements UserDetailsService {

    private final AdminRepository adminRepository;
    private final EmployeeRepository employeeRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return loadEmployeeUserByUsername(username);
    }

    public EmployeeUserDetails loadEmployeeUserByUsername(String username) throws UsernameNotFoundException {
        return adminRepository.findByUsername(username)
                .map(EmployeeUserDetails::new)
                .or(() -> employeeRepository.findByUsername(username).map(EmployeeUserDetails::new))
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
    }

    public EmployeeUserDetails loadEmployeeUserByUsername(String username, String expectedRole)
            throws UsernameNotFoundException {
        if (Role.ROLE_ADMIN.name().equals(expectedRole)) {
            return adminRepository.findByUsername(username)
                    .map(EmployeeUserDetails::new)
                    .orElseThrow(() -> new UsernameNotFoundException("Admin not found: " + username));
        }
        if (Role.ROLE_EMPLOYEE.name().equals(expectedRole)) {
            return employeeRepository.findByUsername(username)
                    .map(EmployeeUserDetails::new)
                    .orElseThrow(() -> new UsernameNotFoundException("Employee not found: " + username));
        }
        return loadEmployeeUserByUsername(username);
    }
}
