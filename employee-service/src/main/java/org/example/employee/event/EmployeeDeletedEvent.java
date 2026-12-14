package org.example.employee.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeDeletedEvent {

    private Long employeeId;
    private Instant deletedAt;
}
