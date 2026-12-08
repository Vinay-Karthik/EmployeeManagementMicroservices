package org.example.auth.mapper;

import org.example.auth.dto.AdminDto;
import org.example.auth.entity.Admin;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AdminMapper {

    @Mapping(target = "role", expression = "java(admin.getRole().name())")
    AdminDto toDto(Admin admin);
}
