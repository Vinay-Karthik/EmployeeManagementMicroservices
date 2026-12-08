package org.example.employeemanagement.dto;

import lombok.*;
import org.example.employeemanagement.entity.AttendanceStatus;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceDto {

   private Long attendance_id;
   private Long employeeId;
   private String employeeCode;
   private String employeeName;
   private String employeeEmail;
   private Long departmentId;
   private String departmentName;
   private String departmentCode;
   private LocalDate date;
   private LocalTime checkIn;
   private LocalTime checkOut;
   private AttendanceStatus status;
   private Integer workMinutes;
   private Integer overtimeMinutes;
   private String notes;
   private String markedBy;
}
