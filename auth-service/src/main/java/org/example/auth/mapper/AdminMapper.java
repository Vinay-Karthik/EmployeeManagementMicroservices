package org.example.auth.mapper;

import org.example.auth.dto.AdminSummary;
import org.example.auth.entity.Admin;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AdminMapper {

    AdminSummary toSummary(Admin admin);
}
