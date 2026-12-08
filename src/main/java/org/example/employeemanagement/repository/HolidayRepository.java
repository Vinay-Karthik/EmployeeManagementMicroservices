package org.example.employeemanagement.repository;

import org.example.employeemanagement.entity.Holiday;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface HolidayRepository extends JpaRepository<Holiday, Long> {

    boolean existsByHolidayDate(LocalDate holidayDate);

    Page<Holiday> findByHolidayDateBetween(LocalDate from, LocalDate to, Pageable pageable);

    List<Holiday> findByHolidayDateBetween(LocalDate from, LocalDate to);
}
