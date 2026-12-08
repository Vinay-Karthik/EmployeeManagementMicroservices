package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.Holiday;
import org.example.employeemanagement.gateway.HolidayGateway;
import org.example.employeemanagement.repository.HolidayRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocalHolidayGateway implements HolidayGateway {

    private final HolidayRepository holidayRepository;

    @Override
    public Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to) {
        return holidayRepository.findByHolidayDateBetween(from, to).stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());
    }

    @Override
    public boolean existsByHolidayDate(LocalDate date) {
        return holidayRepository.existsByHolidayDate(date);
    }
}
