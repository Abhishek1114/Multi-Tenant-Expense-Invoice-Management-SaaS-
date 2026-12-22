package com.yourapp.expenseinvoice.tenant.isolation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface IsolationProbeRepository extends JpaRepository<IsolationProbe, UUID> {

    @Query("select p from IsolationProbe p where p.label = :label")
    List<IsolationProbe> findByLabelJpql(@Param("label") String label);

    @Query("select p from IsolationProbe p where p.tenantId = :tenantId")
    List<IsolationProbe> findByTenantIdJpql(@Param("tenantId") UUID tenantId);

    @Transactional
    @Modifying
    @Query("update IsolationProbe p set p.label = :label where p.id = :id")
    int updateLabelJpql(@Param("id") UUID id, @Param("label") String label);

    @Transactional
    @Modifying
    @Query("delete from IsolationProbe p where p.id = :id")
    int deleteByIdJpql(@Param("id") UUID id);

    /** The ONLY safe shape for native SQL: explicit tenant predicate. */
    @Query(value = "select * from isolation_probe where tenant_id = :tenantId", nativeQuery = true)
    List<IsolationProbe> nativeForTenant(@Param("tenantId") UUID tenantId);

    /** Deliberately unsafe: documents that native SQL is NOT covered by @TenantId. */
    @Query(value = "select * from isolation_probe", nativeQuery = true)
    List<IsolationProbe> nativeUnguarded();
}
