package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.entity.EmploymentStatus;
import org.springframework.cache.annotation.Cacheable;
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

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    @Query(
            value = "SELECT e FROM Employee e LEFT JOIN FETCH e.department",
            countQuery = "SELECT COUNT(e) FROM Employee e")
    Page<Employee> findAllWithDetails(Pageable pageable);

    @Query(
            value = "SELECT e FROM Employee e LEFT JOIN FETCH e.department WHERE e.id = :id",
            countQuery = "SELECT COUNT(e) FROM Employee e WHERE e.id = :id")
    Page<Employee> findByIdWithDetails(@Param("id") Long id, Pageable pageable);

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.department WHERE e.id = :id")
    Optional<Employee> findByIdWithDetails(@Param("id") Long id);

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.department WHERE e.id IN :ids")
    List<Employee> findAllWithDepartmentByIdIn(@Param("ids") Collection<Long> ids);

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.department")
    List<Employee> findAllWithDepartment();

    @Query(
            value = "SELECT e FROM Employee e LEFT JOIN FETCH e.department WHERE e.department.id = :departmentId",
            countQuery = "SELECT COUNT(e) FROM Employee e WHERE e.department.id = :departmentId")
    Page<Employee> findByDepartmentIdWithDetails(@Param("departmentId") Long departmentId, Pageable pageable);

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.department WHERE e.enabled = true AND e.employmentStatus = :status "
            + "AND e.hireDate <= :date AND (e.terminationDate IS NULL OR e.terminationDate >= :date)")
    List<Employee> findActiveEmployeesOnDate(@Param("status") EmploymentStatus status, @Param("date") LocalDate date);

    @Cacheable(cacheNames = "users", key = "#username", unless = "#result == null")
    Optional<Employee> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    boolean existsByEmployeeCodeIgnoreCaseAndIdNot(String employeeCode, Long id);

    boolean existsByDepartmentId(Long departmentId);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByDepartmentId(Long departmentId);

    @Query("SELECT e.department.id, COUNT(e) FROM Employee e WHERE e.department.id IN :departmentIds GROUP BY e.department.id")
    List<Object[]> countByDepartmentIds(@Param("departmentIds") Collection<Long> departmentIds);
}
