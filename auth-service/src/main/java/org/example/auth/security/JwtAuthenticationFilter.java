package org.example.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.auth.exception.ExpiredJwtTimeException;
import org.example.auth.exception.InvalidJwtException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AuthUserDetailsService userDetailsService;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            AuthUserDetailsService userDetailsService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return "/auth/login".equals(path) || path.startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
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
                AuthUserDetails user = userDetailsService.loadAuthUserByUsername(username, role);
                if (!user.isEnabled()) {
                    throw new DisabledException("User account is disabled");
                }
                if (tokenVersion == null || tokenVersion != user.getTokenVersion()) {
                    throw new InvalidJwtException("Access token has been invalidated");
                }
                var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            chain.doFilter(request, response);
        } catch (ExpiredJwtException ex) {
            exceptionResolver.resolveException(request, response, null,
                    new ExpiredJwtTimeException("Access token has expired"));
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException | InvalidJwtException | DisabledException ex) {
            exceptionResolver.resolveException(request, response, null,
                    new InvalidJwtException(ex.getMessage()));
        }
    }
}
