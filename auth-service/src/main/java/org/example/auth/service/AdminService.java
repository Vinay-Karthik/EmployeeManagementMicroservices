package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.auth.dto.AdminDto;
import org.example.auth.dto.UpdateAdminProfileRequest;
import org.example.auth.entity.Admin;
import org.example.auth.exception.DuplicateResourceException;
import org.example.auth.exception.ResourceNotFoundException;
import org.example.auth.mapper.AdminMapper;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.example.auth.security.AuthUserDetails;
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
    private final UserCredentialRepository userCredentialRepository;
    private final AdminMapper adminMapper;
    private final KeycloakClientService keycloakClientService;

    @Transactional(readOnly = true)
    public Page<AdminDto> getAll(Pageable pageable) {
        return adminRepository.findAll(pageable).map(adminMapper::toDto);
    }

    @Transactional(readOnly = true)
    public AdminDto getMyProfile(AuthUserDetails currentUser) {
        Admin admin = adminRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));
        return adminMapper.toDto(admin);
    }

    public AdminDto updateMyProfile(UpdateAdminProfileRequest request, AuthUserDetails currentUser) {
        Admin admin = adminRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (adminRepository.existsByEmailIgnoreCaseAndIdNot(email, admin.getId())
                || userCredentialRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email is already registered: " + email);
        }
        admin.setName(request.getName().trim());
        admin.setEmail(email);
        if (keycloakClientService.isEnabled()) {
            String keycloakId = keycloakClientService.ensureUser(
                    admin.getId(),
                    admin.getUsername(),
                    admin.getEmail(),
                    null,
                    admin.isEnabled(),
                    admin.getRole());
            admin.setKeycloakId(keycloakId);
        }
        return adminMapper.toDto(adminRepository.save(admin));
    }
}
