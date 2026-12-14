package org.example.auth;

import lombok.extern.slf4j.Slf4j;
import org.example.auth.entity.Admin;
import org.example.auth.entity.Role;
import org.example.auth.repository.AdminRepository;
import org.example.auth.service.KeycloakClientService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@EnableFeignClients
@Slf4j
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }

    @Bean
    ApplicationRunner createDefaultAdmin(
            AdminRepository adminRepository,
            KeycloakClientService keycloakClientService,
            @Value("${auth.default-admin.password:admin12345}") String defaultAdminPassword) {
        return args -> {
            Admin admin = adminRepository.findByUsername("admin").orElse(null);
            if (admin == null && adminRepository.count() == 0) {
                admin = adminRepository.save(Admin.builder()
                        .username("admin")
                        .name("admin")
                        .email("admin@example.com")
                        .role(Role.ROLE_ADMIN)
                        .enabled(true)
                        .build());
            }
            if (admin != null && keycloakClientService.isEnabled() && admin.getKeycloakId() == null) {
                try {
                    String keycloakId = keycloakClientService.ensureUser(
                            admin.getId(),
                            admin.getUsername(),
                            admin.getEmail(),
                            defaultAdminPassword,
                            admin.isEnabled(),
                            admin.getRole());
                    admin.setKeycloakId(keycloakId);
                    adminRepository.save(admin);
                } catch (Exception ex) {
                    log.warn("Could not sync default admin with Keycloak on startup: {}", ex.getMessage());
                }
            }
        };
    }
}
