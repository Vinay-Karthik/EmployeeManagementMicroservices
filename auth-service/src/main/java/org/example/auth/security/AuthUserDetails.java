package org.example.auth.security;

import lombok.Getter;
import org.example.auth.entity.Admin;
import org.example.auth.entity.Role;
import org.example.auth.entity.UserCredential;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Getter
public class AuthUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String name;
    private final String email;
    private final String password;
    private final Role role;
    private final boolean enabled;
    private final int tokenVersion;

    public AuthUserDetails(Admin admin) {
        Objects.requireNonNull(admin, "Admin must not be null");
        this.id = admin.getId();
        this.username = admin.getUsername();
        this.name = admin.getName();
        this.email = admin.getEmail();
        this.password = admin.getPassword();
        this.role = admin.getRole();
        this.enabled = admin.isEnabled();
        this.tokenVersion = admin.getTokenVersion();
    }

    public AuthUserDetails(UserCredential credential) {
        Objects.requireNonNull(credential, "UserCredential must not be null");
        this.id = credential.getSubjectId();
        this.username = credential.getUsername();
        this.name = credential.getUsername();
        this.email = credential.getEmail();
        this.password = credential.getPassword();
        this.role = credential.getRole();
        this.enabled = credential.isEnabled();
        this.tokenVersion = credential.getTokenVersion();
    }

    public boolean isAdmin() {
        return role == Role.ROLE_ADMIN;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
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
