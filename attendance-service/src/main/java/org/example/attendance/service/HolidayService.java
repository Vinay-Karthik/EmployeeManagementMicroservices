package org.example.attendance.service;

import lombok.RequiredArgsConstructor;
import org.example.attendance.dto.HolidayDto;
import org.example.attendance.entity.Holiday;
import org.example.attendance.exception.DuplicateResourceException;
import org.example.attendance.exception.ResourceNotFoundException;
import org.example.attendance.mapper.HolidayMapper;
import org.example.attendance.repository.HolidayRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class HolidayService {

    private final HolidayRepository holidayRepository;
    private final HolidayMapper holidayMapper;

    @Transactional(readOnly = true)
    public Page<HolidayDto> getAll(Integer year, Pageable pageable) {
        if (year != null) {
            LocalDate start = LocalDate.of(year, 1, 1);
            LocalDate end = LocalDate.of(year, 12, 31);
            return holidayRepository.findByHolidayDateBetween(start, end, pageable)
                    .map(holidayMapper::toDto);
        }
        return holidayRepository.findAll(pageable)
                .map(holidayMapper::toDto);
    }

    @CacheEvict(cacheNames = "holidays", allEntries = true)
    public HolidayDto create(HolidayDto dto) {
        if (holidayRepository.existsByHolidayDate(dto.getHolidayDate())) {
            throw new DuplicateResourceException("Holiday already exists for date: " + dto.getHolidayDate());
        }
        Holiday holiday = Holiday.builder()
                .holidayDate(dto.getHolidayDate())
                .name(dto.getName().trim())
                .paid(dto.getPaid() == null || dto.getPaid())
                .build();
        return holidayMapper.toDto(holidayRepository.save(holiday));
    }

    @CacheEvict(cacheNames = "holidays", allEntries = true)
    public void delete(Long id) {
        if (!holidayRepository.existsById(id)) {
            throw new ResourceNotFoundException("Holiday", "id", id);
        }
        holidayRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "holidays", key = "#from.toString() + ':' + #to.toString()")
    public Set<LocalDate> getHolidayDatesBetween(LocalDate from, LocalDate to) {
        return holidayRepository.findByHolidayDateBetween(from, to).stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public boolean existsByHolidayDate(LocalDate date) {
        return holidayRepository.existsByHolidayDate(date);
    }
}
