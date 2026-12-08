package org.example.gateway.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationGlobalFilter implements GlobalFilter, Ordered {

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/auth/login",
            "/actuator/health",
            "/actuator/info"
    );

    private final GatewayJwtService jwtService;
    private final ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;

    @Value("${gateway.redis.token-check-enabled:false}")
    private boolean tokenCheckEnabled;

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (isPublicPath(path)) {
            return chain.filter(stripIdentityHeaders(exchange));
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return unauthorized(exchange, "Authentication is required");
        }

        String token = authHeader.substring(7).trim();
        final Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (ExpiredJwtException ex) {
            return unauthorized(exchange, "Access token has expired");
        } catch (JwtException | IllegalArgumentException ex) {
            return unauthorized(exchange, "Invalid access token");
        }

        String username = claims.getSubject();
        Object uidObj = claims.get("uid");
        String role = claims.get("role", String.class);
        Integer tokenVersion = claims.get("tokenVersion", Integer.class);

        if (username == null || uidObj == null || role == null || tokenVersion == null) {
            return unauthorized(exchange, "Invalid access token");
        }

        String userId = String.valueOf(uidObj);
        Mono<Boolean> tokenValidMono = verifyTokenStateInRedis(role, userId, tokenVersion);

        return tokenValidMono.flatMap(valid -> {
            if (!valid) {
                return unauthorized(exchange, "Access token has been invalidated");
            }
            ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                    .headers(headers -> {
                        headers.remove("X-User-Id");
                        headers.remove("X-Username");
                        headers.remove("X-User-Role");
                        headers.remove("X-Token-Version");
                        headers.add("X-User-Id", userId);
                        headers.add("X-Username", username);
                        headers.add("X-User-Role", role);
                        headers.add("X-Token-Version", String.valueOf(tokenVersion));
                    })
                    .build();
            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        });
    }

    private Mono<Boolean> verifyTokenStateInRedis(String role, String userId, Integer tokenVersion) {
        if (!tokenCheckEnabled) {
            return Mono.just(true);
        }
        ReactiveStringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return Mono.just(true);
        }
        String key = "auth:token-state:" + role + ":" + userId;
        return redisTemplate.opsForValue().get(key)
                .map(raw -> {
                    // Format: "<enabled>:<tokenVersion>" e.g. "true:0"
                    String[] parts = raw.split(":");
                    if (parts.length != 2) {
                        return true;
                    }
                    boolean enabled = Boolean.parseBoolean(parts[0]);
                    int currentVersion = Integer.parseInt(parts[1]);
                    return enabled && tokenVersion == currentVersion;
                })
                .defaultIfEmpty(true)
                .onErrorResume(ex -> {
                    log.warn("Redis token-state lookup failed for {}: {}", key, ex.getMessage());
                    return Mono.just(true);
                });
    }

    private ServerWebExchange stripIdentityHeaders(ServerWebExchange exchange) {
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-Username");
                    headers.remove("X-User-Role");
                    headers.remove("X-Token-Version");
                })
                .build();
        return exchange.mutate().request(mutated).build();
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(path::startsWith);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> body = Map.of(
                "timestamp", Instant.now().toString(),
                "status", HttpStatus.UNAUTHORIZED.value(),
                "error", "Unauthorized",
                "message", message
        );
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            bytes = "{\"status\":401,\"error\":\"Unauthorized\"}".getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
