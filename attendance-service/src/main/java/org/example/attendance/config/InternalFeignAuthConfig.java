package org.example.attendance.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;

/**
 * Per-client Feign configuration that attaches a service-account Bearer token to internal calls.
 */
public class InternalFeignAuthConfig {

    @Bean
    public RequestInterceptor internalServiceAuthRequestInterceptor(InternalServiceTokenProvider tokenProvider) {
        return template -> {
            if (tokenProvider.isEnabled() && !template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.getAccessToken());
            }
        };
    }
}
