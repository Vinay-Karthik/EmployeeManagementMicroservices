package org.example.attendance.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Feign client for requesting client-credentials tokens from Keycloak.
 */
@FeignClient(name = "keycloak-token", url = "${keycloak.server-url:http://localhost:8180}")
public interface KeycloakTokenFeignClient {

    @PostMapping(
            value = "/realms/{realm}/protocol/openid-connect/token",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE
    )
    JsonNode fetchToken(
            @PathVariable("realm") String realm,
            @RequestBody MultiValueMap<String, String> form
    );
}
