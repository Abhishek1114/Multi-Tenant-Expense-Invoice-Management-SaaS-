package com.yourapp.expenseinvoice.document;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TenantBrandingRepository extends JpaRepository<TenantBranding, UUID> {
    /** At most one row per tenant; the tenant filter comes from @TenantId. */
    @Query("select b from TenantBranding b")
    Optional<TenantBranding> findCurrent();
}
