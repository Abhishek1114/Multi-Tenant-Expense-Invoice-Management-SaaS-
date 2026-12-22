package com.yourapp.expenseinvoice.tenant;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Tells Hibernate which tenant a new Session belongs to (used by @TenantId).
 * With no tenant in context we return NO_TENANT: queries match nothing and inserts are
 * rejected by the tenant_id foreign key. Fail closed, never fail open.
 * Requires Hibernate 6.4+ (Spring Boot 3.2+) for the generic interface.
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<UUID> {

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        return TenantContext.current().orElse(TenantContext.NO_TENANT);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
