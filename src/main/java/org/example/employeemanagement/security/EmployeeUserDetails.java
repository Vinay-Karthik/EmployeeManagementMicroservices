package org.example.employeemanagement.security;

import lombok.Getter;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.entity.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Getter
public class EmployeeUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String name;
    private final String email;
    private final String password;
    private final Role role;
    private final boolean enabled;
    private final int tokenVersion;
    private final Employee employee;
    private final Admin admin;

    public EmployeeUserDetails(Employee employee) {
        Objects.requireNonNull(employee, "Employee must not be null");
        this.id = employee.getId();
        this.username = employee.getUsername();
        this.name = employee.getName();
        this.email = employee.getEmail();
        this.password = employee.getPassword();
        this.role = employee.getRole();
        this.enabled = employee.isEnabled();
        this.tokenVersion = employee.getTokenVersion();
        this.employee = employee;
        this.admin = null;
    }

    public EmployeeUserDetails(Admin admin) {
        Objects.requireNonNull(admin, "Admin must not be null");
        this.id = admin.getId();
        this.username = admin.getUsername();
        this.name = admin.getName();
        this.email = admin.getEmail();
        this.password = admin.getPassword();
        this.role = admin.getRole();
        this.enabled = admin.isEnabled();
        this.tokenVersion = admin.getTokenVersion();
        this.employee = null;
        this.admin = admin;
    }

    public boolean isAdmin() {
        return role == Role.ROLE_ADMIN;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
