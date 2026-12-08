package org.example.employeemanagement.event;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class EmployeeCreatedEvent {
    private Long employeeId;
    private String username;
    private String name;
    private String email;

    public EmployeeCreatedEvent(Long employeeId, String username) {
        this(employeeId, username, username, null);
    }
}
