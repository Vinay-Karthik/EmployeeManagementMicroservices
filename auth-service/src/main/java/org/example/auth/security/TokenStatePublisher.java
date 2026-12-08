package org.example.auth.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.auth.entity.Role;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class TokenStatePublisher {

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Value("${auth.redis.token-state-enabled:false}")
    private boolean tokenStateEnabled;

    @Value("${security.jwt.access-expiration-ms:900000}")
    private long accessExpirationMs;

    public void publish(Role role, Long userId, boolean enabled, int tokenVersion) {
        if (!tokenStateEnabled) {
            return;
        }
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return;
        }
        String key = "auth:token-state:" + role.name() + ":" + userId;
        String value = enabled + ":" + tokenVersion;
        try {
            redisTemplate.opsForValue().set(key, value, Duration.ofMillis(accessExpirationMs));
        } catch (Exception ex) {
            log.warn("Failed to publish token state to Redis for {}: {}", key, ex.getMessage());
        }
    }
}
