package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.Payslip;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PayslipRepository extends JpaRepository<Payslip, Long> {

    Optional<Payslip> findByEmployeeIdAndPayYearAndPayMonth(Long employeeId, int payYear, int payMonth);

    @Query("""
            SELECT p FROM Payslip p
            WHERE p.employeeId = :employeeId
              AND (:year IS NULL OR p.payYear = :year)
              AND (:month IS NULL OR p.payMonth = :month)
            """)
    Page<Payslip> findByEmployeeIdFiltered(
            @Param("employeeId") Long employeeId,
            @Param("year") Integer year,
            @Param("month") Integer month,
            Pageable pageable);

    @Query("""
            SELECT p FROM Payslip p
            WHERE (:year IS NULL OR p.payYear = :year)
              AND (:month IS NULL OR p.payMonth = :month)
            """)
    Page<Payslip> findAllFiltered(
            @Param("year") Integer year,
            @Param("month") Integer month,
            Pageable pageable);

    boolean existsByEmployeeId(Long employeeId);
}
