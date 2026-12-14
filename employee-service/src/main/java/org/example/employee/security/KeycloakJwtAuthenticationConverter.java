package org.example.employee.security;

import lombok.RequiredArgsConstructor;
import org.example.employee.entity.Employee;
import org.example.employee.entity.Role;
import org.example.employee.repository.EmployeeRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Converts a validated Keycloak JWT into an {@link EmployeePrincipal} authentication token.
 */
@Component
@RequiredArgsConstructor
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final String INTERNAL_ROLE = "ROLE_INTERNAL_SERVICE";

    private final EmployeeRepository employeeRepository;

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
        if (username == null || username.isBlank()) {
            username = keycloakId;
        }
        Role role = extractRole(jwt);
        Long uid = extractUid(jwt);

        if (uid == null && role == Role.ROLE_EMPLOYEE) {
            String lookupUsername = username;
            uid = employeeRepository.findByKeycloakId(keycloakId)
                    .or(() -> lookupUsername != null ? employeeRepository.findByUsername(lookupUsername) : java.util.Optional.empty())
                    .map(Employee::getId)
                    .orElse(null);
        }
        if (uid == null) {
            throw new BadCredentialsException("Missing required uid claim in Keycloak token");
        }

        EmployeePrincipal principal = new EmployeePrincipal(uid, username, role);
        return new UsernamePasswordAuthenticationToken(principal, jwt, principal.getAuthorities());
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
