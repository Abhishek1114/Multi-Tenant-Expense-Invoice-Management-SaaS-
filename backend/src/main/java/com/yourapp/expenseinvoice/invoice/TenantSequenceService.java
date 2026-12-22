package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Per-tenant, gapless counters.
 * Gapless because the increment is part of the caller's transaction: if that transaction rolls back,
 * the increment rolls back with it. The row lock is held until the caller commits, which serialises
 * number allocation per tenant (and only per tenant). Keep the surrounding transaction short.
 */
@Service
@RequiredArgsConstructor
public class TenantSequenceService {

    private final TenantSequenceRepository repository;

    @Transactional(propagation = Propagation.MANDATORY)
    public long next(String sequenceName) {
        repository.ensureRow(TenantContext.require(), sequenceName);
        return repository.lockByName(sequenceName)
                .orElseThrow(() -> new IllegalStateException("Sequence row missing: " + sequenceName))
                .takeNext();
    }
}
