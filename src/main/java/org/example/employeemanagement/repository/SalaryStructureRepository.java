package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.SalaryStructure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SalaryStructureRepository extends JpaRepository<SalaryStructure, Long> {

    Optional<SalaryStructure> findByEmployeeId(Long employeeId);

    @Query("SELECT s FROM SalaryStructure s JOIN FETCH s.employee e LEFT JOIN FETCH e.department WHERE e.id = :employeeId")
    Optional<SalaryStructure> findByEmployeeIdWithDetails(@Param("employeeId") Long employeeId);

    @Query("SELECT s FROM SalaryStructure s JOIN FETCH s.employee e LEFT JOIN FETCH e.department")
    List<SalaryStructure> findAllWithDetails();

    boolean existsByEmployeeId(Long employeeId);

    void deleteByEmployeeId(Long employeeId);
}
