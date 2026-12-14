package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.auth.dto.AuthResponse;
import org.example.auth.dto.LoginRequest;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final KeycloakClientService keycloakClientService;

    public AuthResponse login(LoginRequest request) {
        return keycloakClientService.passwordGrantLogin(
                request.getUsername().trim(),
                request.getPassword());
    }
}
