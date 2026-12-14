package org.example.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=true",
        "management.tracing.sampling.probability=1.0",
        "management.tracing.export.enabled=false"
})
@AutoConfigureWebTestClient
class CorrelationIdWebFilterTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ReactiveJwtDecoder reactiveJwtDecoder;

    @Test
    void generatesCorrelationIdAndTraceIdHeadersWhenMissing() {
        webTestClient.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(CorrelationIdWebFilter.CORRELATION_ID_HEADER)
                .expectHeader().exists(CorrelationIdWebFilter.TRACE_ID_HEADER)
                .expectHeader().value(CorrelationIdWebFilter.CORRELATION_ID_HEADER,
                        value -> assertThat(value).isNotBlank())
                .expectHeader().value(CorrelationIdWebFilter.TRACE_ID_HEADER,
                        value -> assertThat(value).hasSize(32));
    }

    @Test
    void preservesIncomingCorrelationIdHeader() {
        webTestClient.get()
                .uri("/actuator/health")
                .header(CorrelationIdWebFilter.CORRELATION_ID_HEADER, "req-corr-12345")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(CorrelationIdWebFilter.CORRELATION_ID_HEADER, "req-corr-12345")
                .expectHeader().exists(CorrelationIdWebFilter.TRACE_ID_HEADER);
    }
}
