package com.yourapp.expenseinvoice.config;

import com.yourapp.expenseinvoice.team.UserDirectory;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.Arrays;
import java.util.List;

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

    private final UserDirectory users;
    private final MeterRegistry metrics;
    private final List<String> allowedOrigins;
    private final String metricsToken;

    public SecurityConfig(JwtService jwtService, TenantRepository tenants, RateLimiter rateLimiter,
                          ObjectMapper objectMapper, UserDirectory users, MeterRegistry metrics,
                          @Value("${app.cors.allowed-origins:}") String allowedOrigins,
                          @Value("${app.metrics.token:}") String metricsToken) {
        this.users = users;
        this.metrics = metrics;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
        this.metricsToken = metricsToken;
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
            .cors(c -> c.configurationSource(corsSource()))
            .headers(h -> h
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        request -> !request.getRequestURI().startsWith("/swagger-ui"),
                        new ContentSecurityPolicyHeaderWriter("default-src 'none'; frame-ancestors 'none'"))))
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()   // guarded by MetricsTokenFilter
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/auth/**").permitAll()
                .requestMatchers("/platform/**").permitAll()   // guarded by X-Platform-Key
                .anyRequest().authenticated())
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(new TenantContextFilter(), JwtAuthenticationFilter.class)
            .addFilterAfter(new TenantGuardFilter(tenants, rateLimiter, objectMapper, users, metrics),
                    TenantContextFilter.class)
            .addFilterBefore(new MetricsTokenFilter(metricsToken), JwtAuthenticationFilter.class);
        return http.build();
    }

    /** Deliberately not a bean: Spring MVC already has a bean of this type. */
    private CorsConfigurationSource corsSource() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(allowedOrigins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Correlation-Id"));
        cors.setExposedHeaders(List.of("Content-Disposition", "Retry-After", "X-Correlation-Id",
                "X-RateLimit-Limit", "X-RateLimit-Remaining"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}