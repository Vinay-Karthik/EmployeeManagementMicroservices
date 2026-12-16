package org.example.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=false"
})
@AutoConfigureWebTestClient
@AutoConfigureObservability
class KeycloakSecurityTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ReactiveJwtDecoder reactiveJwtDecoder;

    @Test
    void rejectsProtectedEndpointWithoutBearerToken() {
        webTestClient.get()
                .uri("/api/employees")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void rejectsMalformedBearerToken() {
        when(reactiveJwtDecoder.decode("not-a-valid-jwt"))
                .thenReturn(Mono.error(new BadJwtException("Invalid token")));

        webTestClient.get()
                .uri("/api/payroll/employees/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void permitsActuatorHealthWithoutToken() {
        webTestClient.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void permitsActuatorPrometheusWithoutToken() {
        webTestClient.get()
                .uri("/actuator/prometheus")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void acceptsAuthenticatedKeycloakJwtAndDoesNotReturnUnauthorized() {
        webTestClient.mutateWith(mockJwt()
                        .jwt(jwt -> jwt
                                .subject("keycloak-uuid-1")
                                .claim("preferred_username", "alice")
                                .claim("uid", 42L)))
                .get()
                .uri("/actuator/info")
                .exchange()
                .expectStatus().isOk();
    }
}
