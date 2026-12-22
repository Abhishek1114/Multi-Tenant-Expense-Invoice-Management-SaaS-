package com.yourapp.expenseinvoice.auth;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.yourapp.expenseinvoice.common.exception.ApiException;

/**
 * Stand-in for Phase 2's TenantContext/CurrentTenantIdentifierResolver. Every tenant-scoped
 * query in this phase goes through tenantId() — Phase 2 will push this into Hibernate instead.
 */
@Component
public class CurrentUserProvider {

    public CurrentUser get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CurrentUser currentUser)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "No authenticated user in context");
        }
        return currentUser;
    }

    public UUID tenantId() { return get().tenantId(); }
    public UUID userId() { return get().userId(); }
}