package org.example.auth.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Declarative Feign client for Keycloak OpenID Connect and Admin REST APIs.
 */
@FeignClient(name = "keycloak-api", url = "${keycloak.server-url:http://localhost:8180}")
public interface KeycloakApiFeignClient {

    @PostMapping(
            value = "/realms/{realm}/protocol/openid-connect/token",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE
    )
    JsonNode fetchToken(
            @PathVariable("realm") String realm,
            @RequestBody MultiValueMap<String, String> form
    );

    @GetMapping("/admin/realms/{realm}/users")
    List<Map<String, Object>> findUsersByUsername(
            @PathVariable("realm") String realm,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestParam("username") String username,
            @RequestParam("exact") boolean exact
    );

    @PostMapping("/admin/realms/{realm}/users")
    ResponseEntity<Void> createUser(
            @PathVariable("realm") String realm,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody Map<String, Object> payload
    );

    @PutMapping("/admin/realms/{realm}/users/{userId}")
    void updateUser(
            @PathVariable("realm") String realm,
            @PathVariable("userId") String userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody Map<String, Object> payload
    );

    @DeleteMapping("/admin/realms/{realm}/users/{userId}")
    void deleteUser(
            @PathVariable("realm") String realm,
            @PathVariable("userId") String userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );

    @GetMapping("/admin/realms/{realm}/roles/{roleName}")
    Map<String, Object> getRealmRole(
            @PathVariable("realm") String realm,
            @PathVariable("roleName") String roleName,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );

    @PostMapping("/admin/realms/{realm}/users/{userId}/role-mappings/realm")
    void assignRealmRoles(
            @PathVariable("realm") String realm,
            @PathVariable("userId") String userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody List<Map<String, Object>> roles
    );

    @PutMapping("/admin/realms/{realm}/users/{userId}/reset-password")
    void resetPassword(
            @PathVariable("realm") String realm,
            @PathVariable("userId") String userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody Map<String, Object> payload
    );

    @PostMapping("/admin/realms/{realm}/users/{userId}/logout")
    void logoutUser(
            @PathVariable("realm") String realm,
            @PathVariable("userId") String userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );
}
