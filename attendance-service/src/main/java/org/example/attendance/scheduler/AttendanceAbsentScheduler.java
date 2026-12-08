package org.example.attendance.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.attendance.service.AttendanceService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@ConditionalOnProperty(name = "attendance.scheduler.enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
@RequiredArgsConstructor
public class AttendanceAbsentScheduler {

    private final AttendanceService attendanceService;

    @Scheduled(cron = "${attendance.absent-mark-cron:0 5 23 * * MON-FRI}")
    public void markDailyAbsentees() {
        int marked = attendanceService.markAbsentForDate(LocalDate.now());
        if (marked > 0) {
            log.info("Marked {} employee(s) as ABSENT for {}", marked, LocalDate.now());
        } else {
            log.debug("Absent marking completed for {}: no missing active employees", LocalDate.now());
        }
    }
}
