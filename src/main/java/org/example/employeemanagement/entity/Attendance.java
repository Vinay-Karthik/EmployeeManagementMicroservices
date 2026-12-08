package org.example.employeemanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(
        name = "attendances",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_attendance_employee_date",
                columnNames = {"employee_id", "attendance_date"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@ToString(exclude = "employee")
public class Attendance extends AuditableEntity {

   @Id
   @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;

   @ManyToOne(fetch = FetchType.LAZY, optional = false)
   @JoinColumn(name = "employee_id", nullable = false)
   private Employee employee;

   @Column(name = "attendance_date", nullable = false)
   private LocalDate date;

   @Column(name = "check_in")
   private LocalTime checkIn;

   @Column(name = "check_out")
   private LocalTime checkOut;

   @Enumerated(EnumType.STRING)
   @Column(name = "status", nullable = false, length = 20)
   private AttendanceStatus status;

   @Column(name = "work_minutes")
   private Integer workMinutes;

   @Column(name = "overtime_minutes")
   private Integer overtimeMinutes;

   @Column(name = "notes", length = 255)
   private String notes;

   @Column(name = "marked_by", length = 50)
   private String markedBy;

   @Override
   public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof Attendance other)) return false;
      return id != null && id.equals(other.id);
   }

   @Override
   public int hashCode() {
      return getClass().hashCode();
   }
}
