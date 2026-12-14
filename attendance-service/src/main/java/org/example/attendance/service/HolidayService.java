package org.example.attendance.service;

import lombok.RequiredArgsConstructor;
import org.example.attendance.entity.Holiday;
import org.example.attendance.repository.HolidayRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class HolidayService {

    private final HolidayRepository holidayRepository;

    @Cacheable(cacheNames = "holidays", key = "#from.toString() + ':' + #to.toString()")
    public Set<LocalDate> getHolidayDatesBetween(LocalDate from, LocalDate to) {
        return holidayRepository.findByHolidayDateBetween(from, to).stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());
    }

    public boolean existsByHolidayDate(LocalDate date) {
        return holidayRepository.existsByHolidayDate(date);
    }
}
