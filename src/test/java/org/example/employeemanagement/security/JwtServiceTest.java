package org.example.employeemanagement.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.WeakKeyException;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQta2V5LWZvci1qdW5pdC10ZXN0cy0xMjM0NTY3OA==";
    private static final String ISSUER = "test-issuer";

    private JwtService jwtService;
    private EmployeeUserDetails userDetails;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, ISSUER, 60_000);

        Admin admin = Admin.builder()
                .id(42L)
                .username("alice")
                .name("Alice")
                .email("alice@example.com")
                .password("hash")
                .role(Role.ROLE_ADMIN)
                .build();
        userDetails = new EmployeeUserDetails(admin);
    }

    @Test
    void issuesTokenWithExpectedClaims() {
        String token = jwtService.generateAccessToken(userDetails);

        Claims claims = jwtService.parse(token);

        assertEquals("alice", claims.getSubject());
        assertEquals(ISSUER, claims.getIssuer());
        assertEquals("ROLE_ADMIN", claims.get("role", String.class));
        assertEquals(42L, claims.get("uid", Long.class));
        assertNotNull(claims.getExpiration());
    }

    @Test
    void rejectsExpiredToken() {
        JwtService expiredService = new JwtService(SECRET, ISSUER, -1_000);
        String token = expiredService.generateAccessToken(userDetails);

        assertThrows(ExpiredJwtException.class, () -> jwtService.parse(token));
    }

    @Test
    void rejectsTamperedToken() {
        String token = jwtService.generateAccessToken(userDetails);
        int index = token.length() / 2;
        char replacement = 'a';
        if (token.charAt(index) == 'a') {
            replacement = 'b';
        }
        String tampered = token.substring(0, index) + replacement + token.substring(index + 1);

        assertThrows(JwtException.class, () -> jwtService.parse(tampered));
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        JwtService otherService = new JwtService(
                "YW5vdGhlci10ZXN0LXNlY3JldC1rZXktbG9uZy1lbm91Z2gtMTIzNDU2Nzg5MA==", ISSUER, 60_000);
        String token = otherService.generateAccessToken(userDetails);

        assertThrows(JwtException.class, () -> jwtService.parse(token));
    }

    @Test
    void rejectsSecretShorterThan256Bits() {
        assertThrows(WeakKeyException.class,
                () -> new JwtService("c2hvcnQ=", ISSUER, 60_000)); // "short"
    }
}
