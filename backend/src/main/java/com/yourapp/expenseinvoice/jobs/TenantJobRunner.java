package com.yourapp.expenseinvoice.jobs;

import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import com.yourapp.expenseinvoice.tenant.Tenant;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantRepository;
import com.yourapp.expenseinvoice.tenant.TenantStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Runs work once per ACTIVE tenant, inside that tenant's context. One failure does not stop the rest. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantJobRunner {

    private final TenantRepository tenants;

    public void forEachActiveTenant(String job, Consumer<UUID> work) {
        for (Tenant tenant : tenants.findByStatus(TenantStatus.ACTIVE)) {
            UUID id = tenant.getId();
            try {
                TenantContext.runAs(id, () -> work.accept(id));
            } catch (RuntimeException e) {
                log.error("Job {} failed for tenant {}", job, id, e);
            }
        }
    }
}
