package org.example.employeemanagement.service;

import lombok.AllArgsConstructor;
import org.example.employeemanagement.dto.DepartmentDto;
import org.example.employeemanagement.dto.EmployeeDto;
import org.example.employeemanagement.entity.Department;
import org.example.employeemanagement.exception.DuplicateResourceException;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.mapper.DepartmentMapper;
import org.example.employeemanagement.mapper.EmployeeMapper;
import org.example.employeemanagement.repository.DepartmentRepository;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Transactional
@AllArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;

    @Transactional(readOnly = true)
    public Page<DepartmentDto> getAll(Pageable pageable) {
        Page<Department> page = departmentRepository.findAll(pageable);
        List<Long> ids = page.getContent().stream().map(Department::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : employeeRepository.countByDepartmentIds(ids)) {
                counts.put((Long) row[0], (Long) row[1]);
            }
        }
        return page.map(d -> departmentMapper.toDto(d, counts.getOrDefault(d.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "departments", key = "#id")
    public DepartmentDto getById(Long id) {
        Department d = departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department", "id", id));
        long count = employeeRepository.countByDepartmentId(id);
        return departmentMapper.toDto(d, count);
    }

    @Transactional(readOnly = true)
    public Page<EmployeeDto> getEmployees(Long id, Pageable pageable) {
        if (!departmentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Department", "id", id);
        }
        return employeeRepository.findByDepartmentIdWithDetails(id, pageable).map(employeeMapper::toDto);
    }

    @Transactional
    public DepartmentDto create(DepartmentDto dto) {
        String name = dto.getName().trim();
        String code = dto.getCode().trim().toUpperCase(Locale.ROOT);

        if (departmentRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Department name already exists: " + name);
        }
        if (departmentRepository.existsByCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Department code already exists: " + code);
        }

        boolean active = true;
        if (dto.getActive() != null) {
            active = dto.getActive();
        }

        Department d = Department.builder()
                .name(name)
                .code(code)
                .description(trimToNull(dto.getDescription()))
                .costCenter(trimToNull(dto.getCostCenter()))
                .active(active)
                .build();
        return departmentMapper.toDto(departmentRepository.save(d), 0L);
    }

    @CacheEvict(cacheNames = "departments", key = "#id")
    @Transactional
    public DepartmentDto update(Long id, DepartmentDto dto) {
        Department d = departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department", "id", id));

        String name = dto.getName().trim();
        String code = dto.getCode().trim().toUpperCase(Locale.ROOT);

        if (departmentRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("Department name already exists: " + name);
        }
        if (departmentRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Department code already exists: " + code);
        }

        d.setName(name);
        d.setCode(code);
        d.setDescription(trimToNull(dto.getDescription()));
        d.setCostCenter(trimToNull(dto.getCostCenter()));
        if (dto.getActive() != null) {
            d.setActive(dto.getActive());
        }
        return departmentMapper.toDto(departmentRepository.save(d), employeeRepository.countByDepartmentId(id));
    }

    @CacheEvict(cacheNames = "departments", key = "#id")
    @Transactional
    public void delete(Long id) {
        if (!departmentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Department", "id", id);
        }
        if (employeeRepository.existsByDepartmentId(id)) {
            throw new IllegalStateException("Cannot delete department with assigned employees");
        }
        departmentRepository.deleteById(id);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }
}
