package com.yourapp.expenseinvoice.config;

import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Fills created_at/updated_at/created_by/updated_by on BaseEntity.
 * Phase 0: no authenticated user exists yet, so the auditor is empty.
 * Phase 1/2: resolve the current userId from the SecurityContext here.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
public class JpaAuditingConfig {

    @Bean
    public AuditorAware<UUID> auditorProvider() {
        return Optional::empty; // TODO Phase 1: current user id from JWT
    }
}
