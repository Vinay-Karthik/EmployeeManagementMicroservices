package org.example.employeemanagement;

import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Role;
import org.example.employeemanagement.repository.AdminRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)
public class EmployeeManagementApplication {

   public static void main(String[] args) {
      SpringApplication.run(EmployeeManagementApplication.class, args);
   }

   @Bean
   ApplicationRunner createDefaultAdmin(AdminRepository adminRepository, PasswordEncoder passwordEncoder) {
      return args -> {
         if (adminRepository.count() == 0) {
            adminRepository.save(Admin.builder()
                    .username("admin")
                    .name("admin")
                    .email("admin@example.com")
                    .password(passwordEncoder.encode("admin12345"))
                    .role(Role.ROLE_ADMIN)
                    .enabled(true)
                    .build());
         }
      };
   }
}
