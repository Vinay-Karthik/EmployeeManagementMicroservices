package org.example.employeemanagement.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.employeemanagement.exception.ExpiredJwtTimeException;
import org.example.employeemanagement.exception.InvalidJwtException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Validates Bearer JWT on each request and populates SecurityContext.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final EmployeeUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, EmployeeUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return "/auth/login".equals(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }

        String token = header.substring(7).trim();
        try {
            Claims claims = jwtService.parse(token);
            String username = claims.getSubject();
            String role = claims.get("role", String.class);
            Integer tokenVersion = claims.get("tokenVersion", Integer.class);

            if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                EmployeeUserDetails user = userDetailsService.loadEmployeeUserByUsername(username, role);
                if (!user.isEnabled()) {
                    throw new DisabledException("User account is disabled");
                }
                if (tokenVersion == null || tokenVersion != user.getTokenVersion()) {
                    throw new InvalidJwtException("Access token has been invalidated");
                }
                var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        } catch (ExpiredJwtException ex) {
            throw new ExpiredJwtTimeException("Access token has expired");
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            throw new InvalidJwtException("Invalid access token");
        }
        chain.doFilter(request, response);
    }
}
