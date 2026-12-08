package org.example.employeemanagement.gateway;

import java.time.LocalDate;
import java.util.Set;

public interface HolidayGateway {

    Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to);

    boolean existsByHolidayDate(LocalDate date);
}
