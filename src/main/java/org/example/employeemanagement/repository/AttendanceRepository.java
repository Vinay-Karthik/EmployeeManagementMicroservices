package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.Attendance;
import org.example.employeemanagement.entity.AttendanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Optional<Attendance> findByEmployeeIdAndDate(Long employeeId, LocalDate date);

    Page<Attendance> findByEmployeeId(Long employeeId, Pageable pageable);

    List<Attendance> findByDateBetween(LocalDate from, LocalDate to);

    List<Attendance> findByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to);

    List<Attendance> findByEmployeeIdAndDateBetweenAndStatus(Long employeeId, LocalDate from, LocalDate to, AttendanceStatus status);

    @Query("SELECT a.employeeId FROM Attendance a WHERE a.date = :date")
    Set<Long> findEmployeeIdsByDate(@Param("date") LocalDate date);

    boolean existsByEmployeeId(Long employeeId);
}
