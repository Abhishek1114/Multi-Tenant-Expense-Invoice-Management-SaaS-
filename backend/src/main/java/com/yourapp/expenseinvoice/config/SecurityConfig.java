package com.yourapp.expenseinvoice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yourapp.expenseinvoice.ratelimit.RateLimiter;
import com.yourapp.expenseinvoice.tenant.TenantGuardFilter;
import com.yourapp.expenseinvoice.tenant.TenantRepository;

import com.yourapp.expenseinvoice.auth.JwtAuthenticationFilter;
import com.yourapp.expenseinvoice.auth.JwtService;
import com.yourapp.expenseinvoice.tenant.TenantContextFilter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtService jwtService;

    private final TenantRepository tenants;
    private final RateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtService jwtService, TenantRepository tenants, RateLimiter rateLimiter,
                          ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.tenants = tenants;
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/auth/**").permitAll()
                .requestMatchers("/platform/**").permitAll()   // guarded by X-Platform-Key
                .anyRequest().authenticated())
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(new TenantContextFilter(), JwtAuthenticationFilter.class)
            .addFilterAfter(new TenantGuardFilter(tenants, rateLimiter, objectMapper), TenantContextFilter.class);
        return http.build();
    }
}