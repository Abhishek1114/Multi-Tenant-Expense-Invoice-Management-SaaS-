package com.yourapp.expenseinvoice.tenant.isolation;

import jakarta.persistence.Entity;
import org.hibernate.annotations.TenantId;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Architectural guard (no DB): every @Entity must carry a @TenantId field unless it is on the
 * explicit global allowlist. A new tenant-owned entity that forgets TenantAwareEntity fails the build.
 */
class TenantEntityConventionsTest {

    private static final Set<String> GLOBAL_ENTITIES = Set.of("Tenant", "Plan");

    @Test
    void everyNonGlobalEntityIsTenantScoped() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));

        List<String> violations = new ArrayList<>();
        int seen = 0;
        for (var bd : scanner.findCandidateComponents("com.yourapp.expenseinvoice")) {
            Class<?> type = Class.forName(bd.getBeanClassName());
            seen++;
            if (!GLOBAL_ENTITIES.contains(type.getSimpleName()) && !hasTenantIdField(type)) {
                violations.add(type.getName());
            }
        }
        assertThat(seen).isGreaterThan(0);
        assertThat(violations).as("entities missing @TenantId").isEmpty();
    }

    private static boolean hasTenantIdField(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) {
                if (f.isAnnotationPresent(TenantId.class)) return true;
            }
        }
        return false;
    }
}
