package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.LeaveRequest;
import org.example.employeemanagement.entity.LeaveStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    @Query(
            value = "SELECT r FROM LeaveRequest r LEFT JOIN FETCH r.employee e LEFT JOIN FETCH e.department LEFT JOIN FETCH r.approver LEFT JOIN FETCH r.approverAdmin",
            countQuery = "SELECT COUNT(r) FROM LeaveRequest r")
    Page<LeaveRequest> findAllWithDetails(Pageable pageable);

    @Query("SELECT COUNT(r) > 0 FROM LeaveRequest r WHERE r.employee.id = :employeeId "
            + "AND r.startDate <= :endDate AND r.endDate >= :startDate AND r.status IN :statuses")
    boolean existsOverlappingRequest(
            @Param("employeeId") Long employeeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<LeaveStatus> statuses);

    @Query("SELECT r FROM LeaveRequest r "
            + "LEFT JOIN FETCH r.employee e "
            + "LEFT JOIN FETCH e.department "
            + "LEFT JOIN FETCH r.approver "
            + "LEFT JOIN FETCH r.approverAdmin "
            + "WHERE r.id = :id")
    Optional<LeaveRequest> findByIdWithDetails(@Param("id") Long id);

    @Query(
            value = "SELECT r FROM LeaveRequest r LEFT JOIN FETCH r.employee e LEFT JOIN FETCH e.department LEFT JOIN FETCH r.approver LEFT JOIN FETCH r.approverAdmin WHERE e.id = :employeeId",
            countQuery = "SELECT COUNT(r) FROM LeaveRequest r WHERE r.employee.id = :employeeId")
    Page<LeaveRequest> findByEmployeeIdWithDetails(@Param("employeeId") Long employeeId, Pageable pageable);

    @Query("SELECT r FROM LeaveRequest r JOIN FETCH r.employee WHERE r.status = :status AND r.startDate <= :endDate AND r.endDate >= :startDate")
    List<LeaveRequest> findByStatusOverlappingRange(
            @Param("status") LeaveStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT DISTINCT r.employee.id FROM LeaveRequest r WHERE r.status = :status AND r.startDate <= :date AND r.endDate >= :date")
    Set<Long> findEmployeeIdsWithStatusOnDate(@Param("status") LeaveStatus status, @Param("date") LocalDate date);

    boolean existsByEmployeeId(Long employeeId);

    boolean existsByApproverId(Long approverId);
}
