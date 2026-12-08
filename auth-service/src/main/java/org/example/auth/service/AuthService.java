package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.auth.dto.AuthResponse;
import org.example.auth.dto.ChangePasswordRequest;
import org.example.auth.dto.LoginRequest;
import org.example.auth.entity.Admin;
import org.example.auth.entity.UserCredential;
import org.example.auth.exception.ResourceNotFoundException;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.example.auth.security.AuthUserDetails;
import org.example.auth.security.JwtService;
import org.example.auth.security.TokenStatePublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    private final AdminRepository adminRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenStatePublisher tokenStatePublisher;

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String username = request.getUsername().trim();
        AuthUserDetails userDetails = adminRepository.findByUsername(username)
                .map(AuthUserDetails::new)
                .or(() -> userCredentialRepository.findByUsername(username).map(AuthUserDetails::new))
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.getPassword(), userDetails.getPassword())) {
            throw new BadCredentialsException("Invalid username or password");
        }

        if (!userDetails.isEnabled()) {
            throw new BadCredentialsException("User account is disabled");
        }

        tokenStatePublisher.publish(
                userDetails.getRole(),
                userDetails.getId(),
                userDetails.isEnabled(),
                userDetails.getTokenVersion());

        return AuthResponse.builder()
                .accessToken(jwtService.generateAccessToken(userDetails))
                .tokenType(TOKEN_TYPE)
                .expiresIn(jwtService.getAccessExpirationSeconds())
                .username(userDetails.getUsername())
                .role(userDetails.getRole().name())
                .build();
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request, AuthUserDetails currentUser) {
        if (currentUser.isAdmin()) {
            Admin admin = adminRepository.findById(currentUser.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));

            if (!passwordEncoder.matches(request.getCurrentPassword(), admin.getPassword())) {
                throw new IllegalArgumentException("Current password is incorrect");
            }

            admin.setPassword(passwordEncoder.encode(request.getNewPassword()));
            admin.setTokenVersion(admin.getTokenVersion() + 1);
            Admin saved = adminRepository.save(admin);
            tokenStatePublisher.publish(saved.getRole(), saved.getId(), saved.isEnabled(), saved.getTokenVersion());
            return;
        }

        UserCredential credential = userCredentialRepository.findBySubjectId(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("UserCredential", "subjectId", currentUser.getId()));

        if (!passwordEncoder.matches(request.getCurrentPassword(), credential.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        credential.setPassword(passwordEncoder.encode(request.getNewPassword()));
        credential.setTokenVersion(credential.getTokenVersion() + 1);
        UserCredential saved = userCredentialRepository.save(credential);
        tokenStatePublisher.publish(saved.getRole(), saved.getSubjectId(), saved.isEnabled(), saved.getTokenVersion());
    }
}
