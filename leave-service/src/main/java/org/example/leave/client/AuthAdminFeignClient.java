package org.example.leave.client;

import org.example.leave.config.InternalFeignAuthConfig;
import org.example.leave.dto.AdminSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(
        name = "auth-service",
        url = "${clients.auth-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface AuthAdminFeignClient {

    @GetMapping("/internal/admins/{id}")
    AdminSummary findById(@PathVariable("id") Long id);

    @PostMapping("/internal/admins/batch")
    List<AdminSummary> findByIds(@RequestBody List<Long> ids);
}
