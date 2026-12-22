package com.yourapp.expenseinvoice.invoice;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TenantSequenceRepository extends JpaRepository<TenantSequence, UUID> {

    /**
     * NATIVE SQL: bypasses @TenantId, so tenant_id is passed explicitly (from TenantContext.require()).
     * Idempotent; a concurrent first-use insert simply waits for the other transaction and does nothing.
     */
    @Modifying
    @Query(value = """
            INSERT INTO tenant_sequence (id, tenant_id, sequence_name, next_value, version)
            VALUES (gen_random_uuid(), :tenantId, :name, 1, 0)
            ON CONFLICT (tenant_id, sequence_name) DO NOTHING
            """, nativeQuery = true)
    void ensureRow(@Param("tenantId") UUID tenantId, @Param("name") String name);

    /** SELECT ... FOR UPDATE; tenant predicate is added by @TenantId. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TenantSequence s where s.sequenceName = :name")
    Optional<TenantSequence> lockByName(@Param("name") String name);
}
