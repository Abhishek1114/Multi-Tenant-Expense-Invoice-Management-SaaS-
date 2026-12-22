package com.yourapp.expenseinvoice.tenant.isolation;

import com.yourapp.expenseinvoice.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceContext;
import org.hibernate.ObjectNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantIsolationTest extends AbstractIsolationTest {

    @PersistenceContext EntityManager em;

    final UUID tenantA = UUID.randomUUID();
    final UUID tenantB = UUID.randomUUID();
    UUID idA;
    UUID idB;

    @BeforeEach
    void seedTwoTenants() {
        idA = inTenant(tenantA, () -> probes.save(new IsolationProbe("a-secret")).getId());
        idB = inTenant(tenantB, () -> probes.save(new IsolationProbe("b-secret")).getId());
        assertThat(rawCount()).as("both tenants' rows really exist").isEqualTo(2);
    }

    // ---------- insert ----------
    @Test
    void tenantIdIsAssignedAutomaticallyOnInsert() {
        assertThat(jdbc.queryForObject("select tenant_id from isolation_probe where id = ?", UUID.class, idA))
            .isEqualTo(tenantA);
        assertThat(jdbc.queryForObject("select tenant_id from isolation_probe where id = ?", UUID.class, idB))
            .isEqualTo(tenantB);
    }

    @Test
    void withoutTenantContextNothingIsVisibleAndInsertIsRejected() {
        assertThat(probes.findAll()).isEmpty();
        assertThatThrownBy(() -> probes.save(new IsolationProbe("orphan")))
            .isInstanceOf(RuntimeException.class); // CHECK/FK rejects the NO_TENANT sentinel
        assertThat(rawCount()).isEqualTo(2);
    }

    // ---------- read ----------
    @Test
    void findByIdOfAnotherTenantsRecordReturnsEmpty() {
        assertThat(inTenant(tenantA, () -> probes.findById(idB))).isEmpty();
        assertThat(inTenant(tenantA, () -> probes.findById(idA))).isPresent();
        assertThat(inTenant(tenantB, () -> probes.findById(idA))).isEmpty();
    }

    @Test
    void entityManagerFindOfAnotherTenantsRecordReturnsNull() {
        // the exact case @Filter gets wrong
        IsolationProbe found = inTenant(tenantA, () -> tx.execute(s -> em.find(IsolationProbe.class, idB)));
        assertThat(found).isNull();
    }

    @Test
    void getReferenceOfAnotherTenantsRecordFailsOnAccess() {
        assertThatThrownBy(() -> inTenant(tenantA,
            () -> tx.execute(s -> em.getReference(IsolationProbe.class, idB).getLabel())))
            .isInstanceOfAny(EntityNotFoundException.class, ObjectNotFoundException.class);
    }

    @Test
    void listCountAndExistsOnlySeeOwnTenant() {
        assertThat(inTenant(tenantA, () -> probes.findAll())).extracting(IsolationProbe::getLabel)
            .containsExactly("a-secret");
        assertThat(inTenant(tenantA, () -> probes.count())).isEqualTo(1);
        assertThat(inTenant(tenantA, () -> probes.existsById(idB))).isFalse();
    }

    @Test
    void jpqlCannotReachOtherTenantEvenWithExplicitPredicates() {
        assertThat(inTenant(tenantA, () -> probes.findByLabelJpql("b-secret"))).isEmpty();
        assertThat(inTenant(tenantA, () -> probes.findByTenantIdJpql(tenantB))).isEmpty();
        assertThat(inTenant(tenantA, () -> probes.findByTenantIdJpql(tenantA))).hasSize(1);
    }

    // ---------- update ----------
    @Test
    void jpqlBulkUpdateOfAnotherTenantsRecordAffectsZeroRows() {
        int updated = inTenant(tenantA, () -> probes.updateLabelJpql(idB, "hacked"));
        assertThat(updated).isZero();
        assertThat(rawLabel(idB)).isEqualTo("b-secret");
    }

    @Test
    void savingADetachedCopyWithAnotherTenantsIdNeverOverwritesIt() {
        IsolationProbe forged = new IsolationProbe("hacked");
        forged.setId(idB);
        try {
            runIn(tenantA, () -> probes.save(forged));
        } catch (RuntimeException expectedOnSomeHibernateVersions) {
            // either an exception or a brand-new row in tenant A is acceptable
        }
        assertThat(rawLabel(idB)).isEqualTo("b-secret");
        assertThat(jdbc.queryForObject("select tenant_id from isolation_probe where id = ?", UUID.class, idB))
            .isEqualTo(tenantB);
    }

    @Test
    void updatingOwnRecordWorks() {
        inTenant(tenantA, () -> probes.updateLabelJpql(idA, "a-renamed"));
        assertThat(rawLabel(idA)).isEqualTo("a-renamed");
    }

    // ---------- delete ----------
    @Test
    void deleteByIdOfAnotherTenantsRecordIsANoOp() {
        try {
            runIn(tenantA, () -> probes.deleteById(idB));
        } catch (RuntimeException ignored) {
            // some Spring Data versions throw on "not found"; either outcome is fine
        }
        assertThat(rawCount()).isEqualTo(2);
    }

    @Test
    void jpqlBulkDeleteOfAnotherTenantsRecordAffectsZeroRows() {
        assertThat(inTenant(tenantA, () -> probes.deleteByIdJpql(idB))).isZero();
        assertThat(rawCount()).isEqualTo(2);
    }

    @Test
    void deleteAllAndDeleteAllInBatchOnlyTouchOwnTenant() {
        runIn(tenantA, () -> probes.deleteAll());
        assertThat(rawCount()).isEqualTo(1);
        assertThat(rawLabel(idB)).isEqualTo("b-secret");

        runIn(tenantA, () -> probes.save(new IsolationProbe("a-again")));
        runIn(tenantA, () -> probes.deleteAllInBatch()); // bulk HQL "delete from ..."
        assertThat(rawCount()).isEqualTo(1);
        assertThat(rawLabel(idB)).isEqualTo("b-secret");
    }

    // ---------- native SQL ----------
    @Test
    void KNOWN_BYPASS_nativeSqlIsNotFilteredByTenantId() {
        List<IsolationProbe> leaked = inTenant(tenantA, () -> probes.nativeUnguarded());
        assertThat(leaked).as("native SQL ignores @TenantId; this documents the bypass").hasSize(2);
    }

    @Test
    void nativeSqlWithExplicitTenantPredicateIsSafe() {
        List<IsolationProbe> own = inTenant(tenantA, () -> probes.nativeForTenant(TenantContext.require()));
        assertThat(own).extracting(IsolationProbe::getLabel).containsExactly("a-secret");
    }

    // ---------- context hygiene ----------
    @Test
    void runAsRestoresThePreviousContextAndClearsWhenThereWasNone() {
        assertThat(TenantContext.current()).isEmpty();
        runIn(tenantA, () -> {
            assertThat(TenantContext.require()).isEqualTo(tenantA);
            runIn(tenantB, () -> assertThat(TenantContext.require()).isEqualTo(tenantB));
            assertThat(TenantContext.require()).isEqualTo(tenantA);
        });
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void contextIsClearedEvenWhenTheWorkThrows() {
        assertThatThrownBy(() -> runIn(tenantA, () -> { throw new IllegalStateException("boom"); }))
            .isInstanceOf(IllegalStateException.class);
        assertThat(TenantContext.current()).isEmpty();
    }
}
