package com.yourapp.expenseinvoice.common.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/**
 * Base class of every tenant-owned entity. OVERWRITES the Phase 0 version
 * (adjust the package to wherever your Phase 0 BaseEntity lives).
 *
 * @TenantId makes Hibernate (a) set tenant_id on insert from the resolver, and
 * (b) append "tenant_id = ?" to HQL/Criteria queries AND em.find()/findById.
 * There is deliberately NO setter: tenant can't be chosen or changed by application code,
 * and the column is updatable=false.
 */
@MappedSuperclass
public abstract class TenantAwareEntity extends BaseEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    public UUID getTenantId() {
        return tenantId;
    }
}
