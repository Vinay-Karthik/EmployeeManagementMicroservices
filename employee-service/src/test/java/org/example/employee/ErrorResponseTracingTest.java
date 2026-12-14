package org.example.employee;

import org.example.employee.client.AuthServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasLength;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "management.tracing.enabled=true",
        "management.tracing.sampling.probability=1.0",
        "management.tracing.export.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ErrorResponseTracingTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthServiceClient authServiceClient;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void errorResponseIncludesTraceIdAndCorrelationId() throws Exception {
        Jwt adminJwt = Jwt.withTokenValue("admin-trace-token")
                .header("alg", "RS256")
                .subject("kc-admin")
                .claim("preferred_username", "admin")
                .claim("uid", 1L)
                .claim("realm_access", Map.of("roles", List.of("ROLE_ADMIN")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        when(jwtDecoder.decode("admin-trace-token")).thenReturn(adminJwt);

        mockMvc.perform(get("/employees/999999")
                        .header("Authorization", "Bearer admin-trace-token")
                        .header("X-Correlation-Id", "emp-err-corr-1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.traceId", hasLength(32)))
                .andExpect(jsonPath("$.correlationId").value("emp-err-corr-1"));
    }
}
