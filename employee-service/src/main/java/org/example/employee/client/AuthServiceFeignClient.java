package org.example.employee.client;

import org.example.employee.config.InternalFeignAuthConfig;
import org.example.employee.dto.ChangePasswordRequest;
import org.example.employee.dto.CredentialExistsResponse;
import org.example.employee.dto.CredentialSyncResponse;
import org.example.employee.dto.SyncCredentialRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(
        name = "auth-service",
        url = "${clients.auth-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface AuthServiceFeignClient {

    @GetMapping("/internal/credentials/exists/username")
    CredentialExistsResponse existsByUsername(@RequestParam("username") String username);

    @GetMapping("/internal/credentials/exists/email")
    CredentialExistsResponse existsByEmail(@RequestParam("email") String email);

    @PutMapping("/internal/credentials")
    CredentialSyncResponse syncCredential(@RequestBody SyncCredentialRequest payload);

    @PostMapping("/internal/credentials/{subjectId}/change-password")
    void changePassword(
            @PathVariable("subjectId") Long subjectId,
            @RequestBody ChangePasswordRequest request
    );
}
