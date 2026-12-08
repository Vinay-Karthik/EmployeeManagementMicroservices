package org.example.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationGlobalFilterTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQta2V5LWZvci1qdW5pdC10ZXN0cy0xMjM0NTY3OA==";
    private static final String ISSUER = "employee-management-test";

    @SuppressWarnings("unchecked")
    private JwtAuthenticationGlobalFilter createFilter() {
        GatewayJwtService jwtService = new GatewayJwtService(SECRET, ISSUER);
        ObjectProvider<ReactiveStringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return new JwtAuthenticationGlobalFilter(jwtService, provider, new ObjectMapper());
    }

    @SuppressWarnings("unchecked")
    private JwtAuthenticationGlobalFilter createFilterWithRedis(String key, String value) {
        GatewayJwtService jwtService = new GatewayJwtService(SECRET, ISSUER);
        ReactiveStringRedisTemplate redisTemplate = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> valueOps = mock(ReactiveValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(key)).thenReturn(Mono.just(value));
        ObjectProvider<ReactiveStringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redisTemplate);
        JwtAuthenticationGlobalFilter filter = new JwtAuthenticationGlobalFilter(jwtService, provider, new ObjectMapper());
        ReflectionTestUtils.setField(filter, "tokenCheckEnabled", true);
        return filter;
    }

    private String mintJwt(Long uid, String username, String role, int tokenVersion) {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim("uid", uid)
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .issuer(ISSUER)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    @Test
    void allowsLoginEndpointWithoutAuthorizationHeaderAndStripsSpoofedHeaders() {
        JwtAuthenticationGlobalFilter filter = createFilter();
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/auth/login")
                .header("X-User-Role", "ROLE_ADMIN")
                .header("X-User-Id", "1")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNotNull(captured.get());
        assertNull(captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
        assertNull(captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void rejectsProtectedEndpointWithoutBearerToken() {
        JwtAuthenticationGlobalFilter filter = createFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/employees").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void rejectsMalformedBearerToken() {
        JwtAuthenticationGlobalFilter filter = createFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/payroll/payslips")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void forwardsTrustedIdentityHeadersForValidJwt() {
        JwtAuthenticationGlobalFilter filter = createFilter();
        String jwt = mintJwt(42L, "alice", "ROLE_EMPLOYEE", 3);

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/employees")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .header("X-User-Role", "ROLE_ADMIN")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        filter.filter(exchange, ex -> {
            captured.set(ex);
            return Mono.empty();
        }).block();

        assertNotNull(captured.get());
        HttpHeaders forwarded = captured.get().getRequest().getHeaders();
        assertEquals("42", forwarded.getFirst("X-User-Id"));
        assertEquals("alice", forwarded.getFirst("X-Username"));
        assertEquals("ROLE_EMPLOYEE", forwarded.getFirst("X-User-Role"));
        assertEquals("3", forwarded.getFirst("X-Token-Version"));
    }

    @Test
    void rejectsInvalidatedTokenWhenRedisVersionDiffersOrAccountDisabled() {
        String jwt = mintJwt(42L, "alice", "ROLE_EMPLOYEE", 3);

        JwtAuthenticationGlobalFilter staleVersionFilter =
                createFilterWithRedis("auth:token-state:ROLE_EMPLOYEE:42", "true:4");
        MockServerWebExchange staleExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/employees")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .build());
        staleVersionFilter.filter(staleExchange, ex -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, staleExchange.getResponse().getStatusCode());

        JwtAuthenticationGlobalFilter disabledFilter =
                createFilterWithRedis("auth:token-state:ROLE_EMPLOYEE:42", "false:3");
        MockServerWebExchange disabledExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/employees")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .build());
        disabledFilter.filter(disabledExchange, ex -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, disabledExchange.getResponse().getStatusCode());

        JwtAuthenticationGlobalFilter matchingFilter =
                createFilterWithRedis("auth:token-state:ROLE_EMPLOYEE:42", "true:3");
        MockServerWebExchange okExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/employees")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .build());
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        matchingFilter.filter(okExchange, ex -> {
            captured.set(ex);
            return Mono.empty();
        }).block();
        assertNotNull(captured.get());
    }
}
