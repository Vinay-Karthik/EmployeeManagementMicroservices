package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DepartmentRepository extends JpaRepository<Department, Long> {

   Optional<Department> findByCodeIgnoreCase(String code);

   boolean existsByNameIgnoreCase(String name);

   boolean existsByCodeIgnoreCase(String code);

   boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

   boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);
}
