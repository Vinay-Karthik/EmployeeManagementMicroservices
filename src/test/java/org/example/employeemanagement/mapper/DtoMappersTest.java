package org.example.employeemanagement.mapper;

import org.example.employeemanagement.dto.AttendanceDto;
import org.example.employeemanagement.dto.DepartmentDto;
import org.example.employeemanagement.dto.EmployeeDto;
import org.example.employeemanagement.entity.Attendance;
import org.example.employeemanagement.entity.AttendanceStatus;
import org.example.employeemanagement.entity.Department;
import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.entity.Role;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class DtoMappersTest {

    private final DepartmentMapper departmentMapper = Mappers.getMapper(DepartmentMapper.class);
    private final EmployeeMapper employeeMapper = Mappers.getMapper(EmployeeMapper.class);
    private final AttendanceMapper attendanceMapper = Mappers.getMapper(AttendanceMapper.class);

    @Test
    void departmentMapperMapsToDto() {
        Department entity = Department.builder()
                .id(10L)
                .name("Engineering")
                .code("ENG")
                .build();

        DepartmentDto dto = departmentMapper.toDto(entity);
        assertEquals(10L, dto.getDepartment_id());
        assertEquals("Engineering", dto.getName());
        assertEquals("ENG", dto.getCode());
    }

    @Test
    void employeeMapperMapsToDtoWithAndWithoutDepartment() {
        Department eng = Department.builder().id(5L).name("Engineering").code("ENG").build();
        Employee employee = Employee.builder()
                .id(42L)
                .username("alice")
                .name("Alice Smith")
                .email("alice@example.com")
                .hireDate(LocalDate.of(2025, 1, 15))
                .role(Role.ROLE_EMPLOYEE)
                .department(eng)
                .build();

        EmployeeDto dto = employeeMapper.toDto(employee);
        assertEquals(42L, dto.getEmployee_Id());
        assertEquals("alice", dto.getUsername());
        assertEquals("Alice Smith", dto.getName());
        assertEquals("alice@example.com", dto.getEmail());
        assertEquals(LocalDate.of(2025, 1, 15), dto.getHireDate());
        assertEquals("ROLE_EMPLOYEE", dto.getRole());
        assertEquals(5L, dto.getDepartmentId());
        assertEquals("Engineering", dto.getDepartmentName());
        assertEquals("ENG", dto.getDepartmentCode());

        employee.setDepartment(null);
        EmployeeDto withoutDept = employeeMapper.toDto(employee);
        assertNull(withoutDept.getDepartmentId());
        assertNull(withoutDept.getDepartmentName());
        assertNull(withoutDept.getDepartmentCode());
    }

    @Test
    void attendanceMapperMapsToDtoWithEmployeeAndDepartment() {
        Department dept = Department.builder().id(2L).name("Finance").code("FIN").build();
        Employee emp = Employee.builder()
                .id(7L)
                .username("bob")
                .name("Bob")
                .email("bob@example.com")
                .role(Role.ROLE_EMPLOYEE)
                .department(dept)
                .build();

        Attendance attendance = Attendance.builder()
                .id(99L)
                .employee(emp)
                .date(LocalDate.of(2026, 3, 1))
                .checkIn(LocalTime.of(9, 15))
                .checkOut(LocalTime.of(17, 30))
                .status(AttendanceStatus.LATE)
                .build();

        AttendanceDto dto = attendanceMapper.toDto(attendance);
        assertEquals(99L, dto.getAttendance_id());
        assertEquals(7L, dto.getEmployeeId());
        assertEquals("Bob", dto.getEmployeeName());
        assertEquals("bob@example.com", dto.getEmployeeEmail());
        assertEquals(2L, dto.getDepartmentId());
        assertEquals("Finance", dto.getDepartmentName());
        assertEquals("FIN", dto.getDepartmentCode());
        assertEquals(LocalDate.of(2026, 3, 1), dto.getDate());
        assertEquals(LocalTime.of(9, 15), dto.getCheckIn());
        assertEquals(LocalTime.of(17, 30), dto.getCheckOut());
        assertEquals(AttendanceStatus.LATE, dto.getStatus());
    }
}
