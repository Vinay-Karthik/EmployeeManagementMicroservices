package org.example.employeemanagement.service;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.dto.AdminDto;
import org.example.employeemanagement.dto.UpdateAdminProfileRequest;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.exception.DuplicateResourceException;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.mapper.AdminMapper;
import org.example.employeemanagement.repository.AdminRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.example.employeemanagement.security.EmployeeUserDetails;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
@RequiredArgsConstructor
public class AdminService {

    private final AdminRepository adminRepository;
    private final EmployeeRepository employeeRepository;
    private final AdminMapper adminMapper;

    @Transactional(readOnly = true)
    public Page<AdminDto> getAll(Pageable pageable) {
        return adminRepository.findAll(pageable).map(adminMapper::toDto);
    }

    @Transactional(readOnly = true)
    public AdminDto getMyProfile(EmployeeUserDetails currentUser) {
        Admin admin = adminRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));
        return adminMapper.toDto(admin);
    }

    @CacheEvict(cacheNames = "admins", key = "#result.username")
    public AdminDto updateMyProfile(UpdateAdminProfileRequest request, EmployeeUserDetails currentUser) {
        Admin admin = adminRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));

        String email = request.getEmail().trim().toLowerCase();
        if (adminRepository.existsByEmailIgnoreCase(email) || employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email is already registered: " + email);
        }
        admin.setName(request.getName().trim());
        admin.setEmail(email);
        return adminMapper.toDto(adminRepository.save(admin));
    }
}
