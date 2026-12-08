package org.example.employee.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.employee.entity.Role;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

@Component
public class GatewayOrJwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final HandlerExceptionResolver exceptionResolver;

    public GatewayOrJwtAuthenticationFilter(
            JwtService jwtService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.jwtService = jwtService;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String headerUserId = request.getHeader("X-User-Id");
            String headerUsername = request.getHeader("X-Username");
            String headerRole = request.getHeader("X-User-Role");

            if (headerUserId != null && headerUsername != null && headerRole != null) {
                try {
                    Long uid = Long.parseLong(headerUserId);
                    Role role = Role.valueOf(headerRole);
                    setAuthentication(request, new EmployeePrincipal(uid, headerUsername, role));
                    filterChain.doFilter(request, response);
                    return;
                } catch (IllegalArgumentException ex) {
                    exceptionResolver.resolveException(request, response, null,
                            new BadCredentialsException("Invalid gateway identity headers"));
                    return;
                }
            }

            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7).trim();
                try {
                    Claims claims = jwtService.parse(token);
                    String username = claims.getSubject();
                    Object uidObj = claims.get("uid");
                    String roleClaim = claims.get("role", String.class);
                    if (username == null || uidObj == null || roleClaim == null) {
                        exceptionResolver.resolveException(request, response, null,
                                new BadCredentialsException("Invalid access token"));
                        return;
                    }
                    Long uid = ((Number) uidObj).longValue();
                    Role role = Role.valueOf(roleClaim);
                    setAuthentication(request, new EmployeePrincipal(uid, username, role));
                } catch (ExpiredJwtException ex) {
                    exceptionResolver.resolveException(request, response, null,
                            new BadCredentialsException("Access token has expired"));
                    return;
                } catch (JwtException | IllegalArgumentException ex) {
                    exceptionResolver.resolveException(request, response, null,
                            new BadCredentialsException("Invalid access token"));
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private void setAuthentication(HttpServletRequest request, EmployeePrincipal principal) {
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
