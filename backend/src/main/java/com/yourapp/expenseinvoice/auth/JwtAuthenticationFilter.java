package com.yourapp.expenseinvoice.auth;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Set when the caller was authenticated by a token from this filter. */
    public static final String JWT_AUTHENTICATED = JwtAuthenticationFilter.class.getName() + ".jwt";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain chain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = jwtService.parseClaims(token);
                if (!jwtService.isRefreshToken(claims)) { // refresh tokens are only valid at /auth/refresh
                    CurrentUser currentUser = new CurrentUser(
                        jwtService.getUserId(claims),
                        jwtService.getTenantId(claims),
                        claims.get("email", String.class),
                        jwtService.getRole(claims));

                    var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + currentUser.role()));
                    var authentication = new UsernamePasswordAuthenticationToken(currentUser, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    request.setAttribute(JWT_AUTHENTICATED, Boolean.TRUE);
                }
            } catch (JwtException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}