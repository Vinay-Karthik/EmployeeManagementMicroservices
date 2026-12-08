package org.example.employeemanagement.dto;

import lombok.*;
import org.example.employeemanagement.entity.EmploymentStatus;
import org.example.employeemanagement.entity.EmploymentType;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmployeeDto {

   private Long employee_Id;
   private String employeeCode;
   private String username;
   private String name;
   private String email;
   private String phone;
   private String jobTitle;
   private LocalDate hireDate;
   private LocalDate terminationDate;
   private String role;
   private EmploymentType employmentType;
   private EmploymentStatus employmentStatus;
   private boolean enabled;
   private Long departmentId;
   private String departmentName;
   private String departmentCode;
}
