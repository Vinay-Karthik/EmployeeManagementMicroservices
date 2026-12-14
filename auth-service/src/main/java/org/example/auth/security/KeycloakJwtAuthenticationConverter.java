package org.example.auth.security;

import lombok.RequiredArgsConstructor;
import org.example.auth.entity.Role;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Converts a validated Keycloak JWT into an {@link AuthUserDetails} authentication token.
 */
@Component
@RequiredArgsConstructor
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final String INTERNAL_ROLE = "ROLE_INTERNAL_SERVICE";

    private final AdminRepository adminRepository;
    private final UserCredentialRepository userCredentialRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (hasRoleClaim(jwt, INTERNAL_ROLE)
                && !hasRoleClaim(jwt, Role.ROLE_ADMIN.name())
                && !hasRoleClaim(jwt, Role.ROLE_EMPLOYEE.name())) {
            String serviceName = jwt.getClaimAsString("preferred_username");
            if (serviceName == null || serviceName.isBlank()) {
                serviceName = jwt.getClaimAsString("azp");
            }
            return new UsernamePasswordAuthenticationToken(
                    serviceName != null ? serviceName : jwt.getSubject(),
                    jwt,
                    List.of(new SimpleGrantedAuthority(INTERNAL_ROLE)));
        }

        String keycloakId = jwt.getSubject();
        String username = jwt.getClaimAsString("preferred_username");
        Long uid = extractUid(jwt);
        Role role = extractRole(jwt);

        AuthUserDetails userDetails = resolveUser(role, keycloakId, uid, username)
                .orElseThrow(() -> new BadCredentialsException("User account is not registered"));

        if (!userDetails.isEnabled()) {
            throw new BadCredentialsException("User account is disabled");
        }

        return new UsernamePasswordAuthenticationToken(userDetails, jwt, userDetails.getAuthorities());
    }

    private Optional<AuthUserDetails> resolveUser(Role role, String keycloakId, Long uid, String username) {
        if (role == Role.ROLE_ADMIN) {
            return adminRepository.findByKeycloakId(keycloakId)
                    .or(() -> uid != null ? adminRepository.findById(uid) : Optional.empty())
                    .or(() -> username != null ? adminRepository.findByUsername(username) : Optional.empty())
                    .map(AuthUserDetails::new);
        }
        return userCredentialRepository.findByKeycloakId(keycloakId)
                .or(() -> uid != null ? userCredentialRepository.findBySubjectId(uid) : Optional.empty())
                .or(() -> username != null ? userCredentialRepository.findByUsername(username) : Optional.empty())
                .map(AuthUserDetails::new);
    }

    private Long extractUid(Jwt jwt) {
        Object uidObj = jwt.getClaim("uid");
        if (uidObj instanceof Number num) {
            return num.longValue();
        }
        if (uidObj instanceof String str && !str.isBlank()) {
            try {
                return Long.parseLong(str.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private boolean hasRoleClaim(Jwt jwt, String roleName) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof List<?> roles && roles.contains(roleName)) {
            return true;
        }
        return roleName.equals(jwt.getClaimAsString("role"));
    }

    private Role extractRole(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof List<?> roles) {
            if (roles.contains(Role.ROLE_ADMIN.name())) {
                return Role.ROLE_ADMIN;
            }
            if (roles.contains(Role.ROLE_EMPLOYEE.name())) {
                return Role.ROLE_EMPLOYEE;
            }
        }
        String directRole = jwt.getClaimAsString("role");
        if (directRole != null && !directRole.isBlank()) {
            try {
                return Role.valueOf(directRole);
            } catch (IllegalArgumentException ignored) {
                // Fall through
            }
        }
        throw new BadCredentialsException("Missing required role claim in Keycloak token");
    }
}
