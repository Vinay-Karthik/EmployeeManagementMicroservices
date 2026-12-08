package org.example.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SyncApprovedLeaveRequest {

    @NotNull
    private Long employeeId;

    @NotBlank
    private String leaveType;

    private boolean halfDay;

    @NotEmpty
    private List<LocalDate> workingDates;
}
