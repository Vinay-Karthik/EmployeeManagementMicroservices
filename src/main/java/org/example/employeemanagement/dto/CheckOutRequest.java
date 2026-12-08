package org.example.employeemanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CheckOutRequest {

   @NotNull(message = "Employee ID is required")
   @Positive(message = "Employee ID must be positive")
   private Long employeeId;

   @NotNull(message = "Attendance date is required")
   private LocalDate date;

   @NotNull(message = "Check-out time is required")
   private LocalTime checkOut;
}
