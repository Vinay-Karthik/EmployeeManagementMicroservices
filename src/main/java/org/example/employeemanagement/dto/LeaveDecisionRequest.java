package org.example.employeemanagement.dto;

import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaveDecisionRequest {

    @Size(max = 500, message = "Decision notes must not exceed 500 characters")
    private String decisionNotes;
}
