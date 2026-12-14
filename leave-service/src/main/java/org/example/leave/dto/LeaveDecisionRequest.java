package org.example.leave.dto;

import jakarta.validation.constraints.Size;

public record LeaveDecisionRequest(
        @Size(max = 500, message = "Decision notes must not exceed 500 characters")
        String decisionNotes
) {
}
