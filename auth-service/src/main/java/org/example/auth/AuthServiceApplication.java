package org.example.auth;

import org.example.auth.entity.Admin;
import org.example.auth.entity.Role;
import org.example.auth.repository.AdminRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }

    @Bean
    ApplicationRunner createDefaultAdmin(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            @Value("${auth.default-admin.password:admin12345}") String defaultAdminPassword) {
        return args -> {
            if (adminRepository.count() == 0) {
                adminRepository.save(Admin.builder()
                        .username("admin")
                        .name("admin")
                        .email("admin@example.com")
                        .password(passwordEncoder.encode(defaultAdminPassword))
                        .role(Role.ROLE_ADMIN)
                        .enabled(true)
                        .build());
            }
        };
    }
}
