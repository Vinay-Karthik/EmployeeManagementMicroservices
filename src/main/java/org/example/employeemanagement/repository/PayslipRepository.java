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

    @Query(
            value = """
                    SELECT p FROM Payslip p
                    JOIN FETCH p.employee e
                    LEFT JOIN FETCH e.department
                    WHERE e.id = :employeeId
                      AND (:year IS NULL OR p.payYear = :year)
                      AND (:month IS NULL OR p.payMonth = :month)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Payslip p
                    WHERE p.employee.id = :employeeId
                      AND (:year IS NULL OR p.payYear = :year)
                      AND (:month IS NULL OR p.payMonth = :month)
                    """
    )
    Page<Payslip> findByEmployeeIdWithDetails(
            @Param("employeeId") Long employeeId,
            @Param("year") Integer year,
            @Param("month") Integer month,
            Pageable pageable);

    @Query(
            value = """
                    SELECT p FROM Payslip p
                    JOIN FETCH p.employee e
                    LEFT JOIN FETCH e.department
                    WHERE (:year IS NULL OR p.payYear = :year)
                      AND (:month IS NULL OR p.payMonth = :month)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Payslip p
                    WHERE (:year IS NULL OR p.payYear = :year)
                      AND (:month IS NULL OR p.payMonth = :month)
                    """
    )
    Page<Payslip> findAllWithDetails(
            @Param("year") Integer year,
            @Param("month") Integer month,
            Pageable pageable);

    boolean existsByEmployeeId(Long employeeId);
}
