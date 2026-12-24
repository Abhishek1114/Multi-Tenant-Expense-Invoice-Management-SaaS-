package com.yourapp.expenseinvoice.tenant;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {
    boolean existsBySubdomain(String subdomain);
    Optional<Tenant> findBySubdomain(String subdomain);
    java.util.List<Tenant> findByStatus(TenantStatus status);

    @org.springframework.data.jpa.repository.Query(
            "select new com.yourapp.expenseinvoice.tenant.TenantGate(t.status, t.plan.name) from Tenant t where t.id = :id")
    Optional<TenantGate> findGate(@org.springframework.data.repository.query.Param("id") UUID id);
}