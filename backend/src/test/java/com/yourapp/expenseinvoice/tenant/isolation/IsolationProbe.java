package com.yourapp.expenseinvoice.tenant.isolation;

import jakarta.persistence.*;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/** Test-only tenant-owned entity: proves the @TenantId mechanism with zero manual filtering. */
@Entity
@Table(name = "isolation_probe")
public class IsolationProbe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String label;

    protected IsolationProbe() {}

    public IsolationProbe(String label) {
        this.label = label;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
}
