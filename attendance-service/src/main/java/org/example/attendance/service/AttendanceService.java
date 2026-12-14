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

    public AttendanceDto checkIn(CheckInRequest req, UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(req.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", req.employeeId()));
        checkEmployeeAccess(emp.id(), currentUser);

        if (!emp.isActiveForWork()) {
            throw new IllegalStateException("Cannot record attendance for a terminated or disabled employee");
        }

        if (attendanceRepository.findByEmployeeIdAndDate(emp.id(), req.date()).isPresent()) {
            throw new DuplicateResourceException("Attendance already recorded for employee on " + req.date());
        }

        AttendanceStatus status = req.checkIn().isAfter(lateThreshold)
                ? AttendanceStatus.LATE
                : AttendanceStatus.PRESENT;

        Attendance a = Attendance.builder()
                .employeeId(emp.id())
                .date(req.date())
                .checkIn(req.checkIn())
                .status(status)
                .markedBy(currentUser.getUsername())
                .build();

        return attendanceMapper.toDto(attendanceRepository.save(a), emp);
    }

    public AttendanceDto checkOut(CheckOutRequest req, UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(req.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", req.employeeId()));
        checkEmployeeAccess(emp.id(), currentUser);

        Attendance a = attendanceRepository.findByEmployeeIdAndDate(req.employeeId(), req.date())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attendance not found for employee " + req.employeeId() + " on " + req.date()));

        if (a.getCheckOut() != null) {
            throw new DuplicateResourceException("Employee has already checked out on " + req.date());
        }
        if (a.getCheckIn() != null && !req.checkOut().isAfter(a.getCheckIn())) {
            throw new IllegalArgumentException("Check-out time must be after check-in time");
        }

        a.setCheckOut(req.checkOut());
        if (a.getCheckIn() != null) {
            int workMinutes = (int) Duration.between(a.getCheckIn(), req.checkOut()).toMinutes();
            int overtimeMinutes = Math.max(0, workMinutes - standardWorkMinutes);
            a.setWorkMinutes(workMinutes);
            a.setOvertimeMinutes(overtimeMinutes);
            if (workMinutes < halfDayThresholdMinutes) {
                a.setStatus(AttendanceStatus.HALF_DAY);
            }
        }
        return attendanceMapper.toDto(attendanceRepository.save(a), emp);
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
        String note = "Approved " + request.leaveType();
        if (request.halfDay()) {
            note = note + " (Half Day)";
        }

        for (LocalDate date : request.workingDates()) {
            Optional<Attendance> existingOpt = attendanceRepository.findByEmployeeIdAndDate(request.employeeId(), date);
            if (existingOpt.isEmpty()) {
                attendanceRepository.save(Attendance.builder()
                        .employeeId(request.employeeId())
                        .date(date)
                        .status(AttendanceStatus.ON_LEAVE)
                        .notes(note)
                        .markedBy(LEAVE_ATTENDANCE_MARKER)
                        .build());
            } else {
                Attendance existing = existingOpt.get();
                if (existing.getStatus() == AttendanceStatus.ABSENT || !request.halfDay()) {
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
}
