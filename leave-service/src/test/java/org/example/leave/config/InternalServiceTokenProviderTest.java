package org.example.leave.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.example.leave.client.KeycloakTokenFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalServiceTokenProviderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void fetchesFreshTokenOnEveryCallWithoutCaching() {
        ObjectProvider<KeycloakTokenFeignClient> provider = mock(ObjectProvider.class);
        KeycloakTokenFeignClient tokenClient = mock(KeycloakTokenFeignClient.class);
        when(provider.getObject()).thenReturn(tokenClient);

        ObjectNode first = objectMapper.createObjectNode().put("access_token", "token-1").put("expires_in", 300);
        ObjectNode second = objectMapper.createObjectNode().put("access_token", "token-2").put("expires_in", 300);
        when(tokenClient.fetchToken(eq("employee-management"), any())).thenReturn(first, second);

        InternalServiceTokenProvider tokenProvider = new InternalServiceTokenProvider(
                provider, true, "employee-management", "ems-internal-service", "secret");

        assertThat(tokenProvider.getAccessToken()).isEqualTo("token-1");
        assertThat(tokenProvider.getAccessToken()).isEqualTo("token-2");
        verify(tokenClient, times(2)).fetchToken(eq("employee-management"), any());
    }
}
