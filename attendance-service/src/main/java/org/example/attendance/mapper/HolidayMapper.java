package org.example.attendance.mapper;

import org.example.attendance.dto.HolidayDto;
import org.example.attendance.entity.Holiday;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface HolidayMapper {

    HolidayDto toDto(Holiday holiday);
}
