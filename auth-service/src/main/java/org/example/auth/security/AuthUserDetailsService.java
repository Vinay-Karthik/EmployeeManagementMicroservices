package org.example.auth.security;

import lombok.RequiredArgsConstructor;
import org.example.auth.entity.Role;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthUserDetailsService implements UserDetailsService {

    private final AdminRepository adminRepository;
    private final UserCredentialRepository userCredentialRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return loadAuthUserByUsername(username);
    }

    public AuthUserDetails loadAuthUserByUsername(String username) throws UsernameNotFoundException {
        return adminRepository.findByUsername(username)
                .map(AuthUserDetails::new)
                .or(() -> userCredentialRepository.findByUsername(username).map(AuthUserDetails::new))
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
    }

    public AuthUserDetails loadAuthUserByUsername(String username, String expectedRole)
            throws UsernameNotFoundException {
        if (Role.ROLE_ADMIN.name().equals(expectedRole)) {
            return adminRepository.findByUsername(username)
                    .map(AuthUserDetails::new)
                    .orElseThrow(() -> new UsernameNotFoundException("Admin not found: " + username));
        }
        if (Role.ROLE_EMPLOYEE.name().equals(expectedRole)) {
            return userCredentialRepository.findByUsername(username)
                    .map(AuthUserDetails::new)
                    .orElseThrow(() -> new UsernameNotFoundException("User credential not found: " + username));
        }
        return loadAuthUserByUsername(username);
    }
}
