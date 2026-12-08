package org.example.employeemanagement.service;

import lombok.AllArgsConstructor;
import org.example.employeemanagement.dto.ChangePasswordRequest;
import org.example.employeemanagement.dto.auth.AuthResponse;
import org.example.employeemanagement.dto.auth.LoginRequest;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.example.employeemanagement.security.EmployeeUserDetails;
import org.example.employeemanagement.security.JwtService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@AllArgsConstructor
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    private final AdminRepository adminRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String username = request.getUsername().trim();
        EmployeeUserDetails userDetails = adminRepository.findByUsername(username)
                .map(EmployeeUserDetails::new)
                .or(() -> employeeRepository.findByUsername(username).map(EmployeeUserDetails::new))
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.getPassword(), userDetails.getPassword())) {
            throw new BadCredentialsException("Invalid username or password");
        }

        if (!userDetails.isEnabled()) {
            throw new BadCredentialsException("User account is disabled");
        }

        return buildAuthResponse(userDetails);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "admins", key = "#currentUser.username"),
            @CacheEvict(cacheNames = "users", key = "#currentUser.username")
    })
    @Transactional
    public void changePassword(ChangePasswordRequest request, EmployeeUserDetails currentUser) {
        if (currentUser.isAdmin()) {
            Admin admin = adminRepository.findById(currentUser.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));

            if (!passwordEncoder.matches(request.getCurrentPassword(), admin.getPassword())) {
                throw new IllegalArgumentException("Current password is incorrect");
            }

            admin.setPassword(passwordEncoder.encode(request.getNewPassword()));
            admin.setTokenVersion(admin.getTokenVersion() + 1);
            adminRepository.save(admin);
            return;
        }

        Employee employee = employeeRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", currentUser.getId()));

        if (!passwordEncoder.matches(request.getCurrentPassword(), employee.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        employee.setPassword(passwordEncoder.encode(request.getNewPassword()));
        employee.setTokenVersion(employee.getTokenVersion() + 1);
        employeeRepository.save(employee);
    }

    private AuthResponse buildAuthResponse(EmployeeUserDetails userDetails) {
        return AuthResponse.builder()
                .accessToken(jwtService.generateAccessToken(userDetails))
                .tokenType(TOKEN_TYPE)
                .expiresIn(jwtService.getAccessExpirationSeconds())
                .username(userDetails.getUsername())
                .role(userDetails.getRole().name())
                .build();
    }
}
