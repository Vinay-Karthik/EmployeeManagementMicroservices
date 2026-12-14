package org.example.attendance.service;

import org.example.attendance.client.EmployeeServiceClient;
import org.example.attendance.client.LeaveServiceClient;
import org.example.attendance.dto.*;
import org.example.attendance.entity.Attendance;
import org.example.attendance.entity.AttendanceStatus;
import org.example.attendance.entity.Role;
import org.example.attendance.exception.DuplicateResourceException;
import org.example.attendance.exception.ResourceNotFoundException;
import org.example.attendance.mapper.AttendanceMapper;
import org.example.attendance.repository.AttendanceRepository;
import org.example.attendance.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

@Service
@Transactional
public class AttendanceService {

    private static final String LEAVE_ATTENDANCE_MARKER = "LEAVE_SYSTEM";

    private final AttendanceRepository attendanceRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final HolidayService holidayService;
    private final LeaveServiceClient leaveServiceClient;
    private final AttendanceMapper attendanceMapper;
    private final Executor asyncClientExecutor;

    public AttendanceService(
            AttendanceRepository attendanceRepository,
            EmployeeServiceClient employeeServiceClient,
            HolidayService holidayService,
            LeaveServiceClient leaveServiceClient,
            AttendanceMapper attendanceMapper,
            @Qualifier("asyncClientExecutor") Executor asyncClientExecutor) {
        this.attendanceRepository = attendanceRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.holidayService = holidayService;
        this.leaveServiceClient = leaveServiceClient;
        this.attendanceMapper = attendanceMapper;
        this.asyncClientExecutor = asyncClientExecutor;
    }

    @Value("${attendance.late-threshold:09:00:00}")
    private LocalTime lateThreshold;

    @Value("${attendance.standard-work-minutes:480}")
    private int standardWorkMinutes;

    @Value("${attendance.half-day-threshold-minutes:240}")
    private int halfDayThresholdMinutes;

    @Transactional(readOnly = true)
    public Page<AttendanceDto> getAll(Pageable pageable, UserPrincipal currentUser) {
        Page<Attendance> page;
        if (currentUser.getRole() == Role.ROLE_ADMIN) {
            page = attendanceRepository.findAll(pageable);
        } else {
            page = attendanceRepository.findByEmployeeId(currentUser.getId(), pageable);
        }
        return mapPageWithEmployees(page);
    }

    @Transactional(readOnly = true)
    public Page<AttendanceDto> getByEmployee(Long employeeId, Pageable pageable, UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        checkEmployeeAccess(emp.id(), currentUser);
        return attendanceRepository.findByEmployeeId(employeeId, pageable)
                .map(a -> attendanceMapper.toDto(a, emp));
    }

    @Transactional(readOnly = true)
    public AttendanceDto getById(Long id, UserPrincipal currentUser) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance", "id", id));
        checkEmployeeAccess(attendance.getEmployeeId(), currentUser);
        EmployeeSummary emp = employeeServiceClient.findById(attendance.getEmployeeId()).orElse(null);
        return attendanceMapper.toDto(attendance, emp);
    }

    @Transactional(readOnly = true)
    public AttendanceSummaryDto getSummary(
            Long employeeId,
            Integer year,
            Integer month,
            UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        checkEmployeeAccess(emp.id(), currentUser);

        LocalDate now = LocalDate.now();
        int targetYear = year != null ? year : now.getYear();
        int targetMonth = month != null ? month : now.getMonthValue();

        YearMonth ym = YearMonth.of(targetYear, targetMonth);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        Set<LocalDate> holidayDates = holidayService.getHolidayDatesBetween(start, end);

        int workingDaysInMonth = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidayDates.contains(d)) {
                workingDaysInMonth++;
            }
        }

        List<Attendance> records = attendanceRepository.findByEmployeeIdAndDateBetween(employeeId, start, end);

        long presentDays = 0;
        long lateDays = 0;
        long halfDays = 0;
        long absentDays = 0;
        long onLeaveDays = 0;
        long holidayDays = 0;
        long totalWorkMinutes = 0;
        long totalOvertimeMinutes = 0;

        for (Attendance record : records) {
            switch (record.getStatus()) {
                case PRESENT -> presentDays++;
                case LATE -> lateDays++;
                case HALF_DAY -> halfDays++;
                case ABSENT -> absentDays++;
                case ON_LEAVE -> onLeaveDays++;
                case HOLIDAY -> holidayDays++;
                case WEEKEND -> {
                }
            }
            if (record.getWorkMinutes() != null) {
                totalWorkMinutes += record.getWorkMinutes();
            }
            if (record.getOvertimeMinutes() != null) {
                totalOvertimeMinutes += record.getOvertimeMinutes();
            }
        }

        return AttendanceSummaryDto.builder()
                .employeeId(emp.id())
                .employeeCode(emp.employeeCode())
                .employeeName(emp.name())
                .year(targetYear)
                .month(targetMonth)
                .workingDaysInMonth(workingDaysInMonth)
                .presentDays(presentDays)
                .lateDays(lateDays)
                .halfDays(halfDays)
                .absentDays(absentDays)
                .onLeaveDays(onLeaveDays)
                .holidayDays(holidayDays)
                .totalWorkMinutes(totalWorkMinutes)
                .totalOvertimeMinutes(totalOvertimeMinutes)
                .build();
    }

    public AttendanceDto checkIn(CheckInRequest req, UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(req.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", req.getEmployeeId()));
        checkEmployeeAccess(emp.id(), currentUser);

        if (!emp.isActiveForWork()) {
            throw new IllegalStateException("Cannot record attendance for a terminated or disabled employee");
        }

        if (attendanceRepository.findByEmployeeIdAndDate(emp.id(), req.getDate()).isPresent()) {
            throw new DuplicateResourceException("Attendance already recorded for employee on " + req.getDate());
        }

        AttendanceStatus status = req.getCheckIn().isAfter(lateThreshold)
                ? AttendanceStatus.LATE
                : AttendanceStatus.PRESENT;

        Attendance a = Attendance.builder()
                .employeeId(emp.id())
                .date(req.getDate())
                .checkIn(req.getCheckIn())
                .status(status)
                .markedBy(currentUser.getUsername())
                .build();

        return attendanceMapper.toDto(attendanceRepository.save(a), emp);
    }

    public AttendanceDto checkOut(CheckOutRequest req, UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(req.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", req.getEmployeeId()));
        checkEmployeeAccess(emp.id(), currentUser);

        Attendance a = attendanceRepository.findByEmployeeIdAndDate(req.getEmployeeId(), req.getDate())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attendance not found for employee " + req.getEmployeeId() + " on " + req.getDate()));

        if (a.getCheckOut() != null) {
            throw new DuplicateResourceException("Employee has already checked out on " + req.getDate());
        }
        if (a.getCheckIn() != null && !req.getCheckOut().isAfter(a.getCheckIn())) {
            throw new IllegalArgumentException("Check-out time must be after check-in time");
        }

        a.setCheckOut(req.getCheckOut());
        if (a.getCheckIn() != null) {
            int workMinutes = (int) Duration.between(a.getCheckIn(), req.getCheckOut()).toMinutes();
            int overtimeMinutes = Math.max(0, workMinutes - standardWorkMinutes);
            a.setWorkMinutes(workMinutes);
            a.setOvertimeMinutes(overtimeMinutes);
            if (workMinutes < halfDayThresholdMinutes) {
                a.setStatus(AttendanceStatus.HALF_DAY);
            }
        }
        return attendanceMapper.toDto(attendanceRepository.save(a), emp);
    }

    public AttendanceDto createManual(ManualAttendanceRequest req, UserPrincipal currentUser) {
        validateTimeRange(req.getCheckIn(), req.getCheckOut());

        EmployeeSummary emp = employeeServiceClient.findById(req.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", req.getEmployeeId()));

        if (attendanceRepository.findByEmployeeIdAndDate(emp.id(), req.getDate()).isPresent()) {
            throw new DuplicateResourceException("Attendance already recorded for employee on " + req.getDate());
        }

        Integer workMinutes = null;
        Integer overtimeMinutes = null;
        if (req.getCheckIn() != null && req.getCheckOut() != null) {
            workMinutes = (int) Duration.between(req.getCheckIn(), req.getCheckOut()).toMinutes();
            overtimeMinutes = Math.max(0, workMinutes - standardWorkMinutes);
        }

        Attendance a = Attendance.builder()
                .employeeId(emp.id())
                .date(req.getDate())
                .checkIn(req.getCheckIn())
                .checkOut(req.getCheckOut())
                .status(req.getStatus())
                .workMinutes(workMinutes)
                .overtimeMinutes(overtimeMinutes)
                .notes(trimToNull(req.getNotes()))
                .markedBy(currentUser.getUsername())
                .build();

        return attendanceMapper.toDto(attendanceRepository.save(a), emp);
    }

    public AttendanceDto update(Long id, UpdateAttendanceRequest req, UserPrincipal currentUser) {
        validateTimeRange(req.getCheckIn(), req.getCheckOut());

        Attendance a = attendanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance", "id", id));

        a.setCheckIn(req.getCheckIn());
        a.setCheckOut(req.getCheckOut());
        a.setStatus(req.getStatus());
        a.setNotes(trimToNull(req.getNotes()));
        a.setMarkedBy(currentUser.getUsername());

        if (req.getCheckIn() != null && req.getCheckOut() != null) {
            int workMinutes = (int) Duration.between(req.getCheckIn(), req.getCheckOut()).toMinutes();
            a.setWorkMinutes(workMinutes);
            a.setOvertimeMinutes(Math.max(0, workMinutes - standardWorkMinutes));
        } else {
            a.setWorkMinutes(null);
            a.setOvertimeMinutes(null);
        }

        Attendance saved = attendanceRepository.save(a);
        EmployeeSummary emp = employeeServiceClient.findById(saved.getEmployeeId()).orElse(null);
        return attendanceMapper.toDto(saved, emp);
    }

    public void delete(Long id) {
        if (!attendanceRepository.existsById(id)) {
            throw new ResourceNotFoundException("Attendance", "id", id);
        }
        attendanceRepository.deleteById(id);
    }

    public int markAbsentForDate(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
            return 0;
        }
        if (holidayService.existsByHolidayDate(date)) {
            return 0;
        }

        CompletableFuture<List<EmployeeSummary>> activeEmployeesFuture = CompletableFuture.supplyAsync(
                () -> employeeServiceClient.findActiveEmployeesOnDate(date), asyncClientExecutor);
        CompletableFuture<Set<Long>> approvedLeaveEmployeeIdsFuture = CompletableFuture.supplyAsync(
                () -> leaveServiceClient.findApprovedLeaveEmployeeIdsOnDate(date), asyncClientExecutor);

        List<EmployeeSummary> activeEmployees = joinFuture(activeEmployeesFuture);
        if (activeEmployees.isEmpty()) {
            return 0;
        }

        Set<Long> recordedEmployeeIds = attendanceRepository.findEmployeeIdsByDate(date);
        Set<Long> approvedLeaveEmployeeIds = joinFuture(approvedLeaveEmployeeIdsFuture);

        List<Attendance> toSave = new ArrayList<>();
        for (EmployeeSummary emp : activeEmployees) {
            if (!recordedEmployeeIds.contains(emp.id()) && !approvedLeaveEmployeeIds.contains(emp.id())) {
                toSave.add(Attendance.builder()
                        .employeeId(emp.id())
                        .date(date)
                        .status(AttendanceStatus.ABSENT)
                        .markedBy("SYSTEM")
                        .build());
            }
        }

        if (toSave.isEmpty()) {
            return 0;
        }
        attendanceRepository.saveAll(toSave);
        return toSave.size();
    }

    @Transactional(readOnly = true)
    public boolean existsByEmployeeId(Long employeeId) {
        return attendanceRepository.existsByEmployeeId(employeeId);
    }

    @Transactional(readOnly = true)
    public List<AttendanceRecordSummary> findRecordSummaries(Long employeeId, LocalDate from, LocalDate to) {
        return attendanceRepository.findByEmployeeIdAndDateBetween(employeeId, from, to).stream()
                .map(a -> new AttendanceRecordSummary(
                        a.getId(),
                        a.getEmployeeId(),
                        a.getDate(),
                        a.getStatus(),
                        a.getOvertimeMinutes()))
                .toList();
    }

    public void syncApprovedLeave(SyncApprovedLeaveRequest request) {
        String note = "Approved " + request.getLeaveType();
        if (request.isHalfDay()) {
            note = note + " (Half Day)";
        }

        for (LocalDate date : request.getWorkingDates()) {
            Optional<Attendance> existingOpt = attendanceRepository.findByEmployeeIdAndDate(request.getEmployeeId(), date);
            if (existingOpt.isEmpty()) {
                attendanceRepository.save(Attendance.builder()
                        .employeeId(request.getEmployeeId())
                        .date(date)
                        .status(AttendanceStatus.ON_LEAVE)
                        .notes(note)
                        .markedBy(LEAVE_ATTENDANCE_MARKER)
                        .build());
            } else {
                Attendance existing = existingOpt.get();
                if (existing.getStatus() == AttendanceStatus.ABSENT || !request.isHalfDay()) {
                    existing.setStatus(AttendanceStatus.ON_LEAVE);
                    existing.setNotes(note);
                    existing.setMarkedBy(LEAVE_ATTENDANCE_MARKER);
                    attendanceRepository.save(existing);
                }
            }
        }
    }

    public void removeSyncedLeaveAttendance(Long employeeId, LocalDate startDate, LocalDate endDate) {
        List<Attendance> leaveAttendances = attendanceRepository.findByEmployeeIdAndDateBetweenAndStatus(
                employeeId, startDate, endDate, AttendanceStatus.ON_LEAVE);

        List<Attendance> toDelete = leaveAttendances.stream()
                .filter(a -> LEAVE_ATTENDANCE_MARKER.equals(a.getMarkedBy()))
                .toList();

        if (!toDelete.isEmpty()) {
            attendanceRepository.deleteAll(toDelete);
        }
    }

    private Page<AttendanceDto> mapPageWithEmployees(Page<Attendance> page) {
        Set<Long> employeeIds = page.getContent().stream()
                .map(Attendance::getEmployeeId)
                .collect(Collectors.toSet());
        Map<Long, EmployeeSummary> employeesById = employeeServiceClient.findByIds(employeeIds);
        return page.map(a -> attendanceMapper.toDto(a, employeesById.get(a.getEmployeeId())));
    }

    private void validateTimeRange(LocalTime checkIn, LocalTime checkOut) {
        if (checkOut != null && checkIn == null) {
            throw new IllegalArgumentException("Check-in time is required when check-out time is provided");
        }
        if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("Check-out time must be after check-in time");
        }
    }

    private void checkEmployeeAccess(Long employeeId, UserPrincipal currentUser) {
        if (!currentUser.isAdmin() && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to access another user's attendance");
        }
    }

    private <T> T joinFuture(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw ex;
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
