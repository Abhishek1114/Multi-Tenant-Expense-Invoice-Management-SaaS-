package com.yourapp.expenseinvoice.platform;

import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.tenant.Tenant;
import com.yourapp.expenseinvoice.tenant.TenantRepository;
import com.yourapp.expenseinvoice.tenant.TenantStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformService {

    public record TenantView(UUID id, String name, String subdomain, TenantStatus status, String plan) {}

    private final TenantRepository tenants;

    @Transactional(readOnly = true)
    public TenantView get(UUID id) {
        return view(find(id));
    }

    @Transactional
    public TenantView setStatus(UUID id, TenantStatus status) {
        Tenant tenant = find(id);
        tenant.setStatus(status);
        log.info("Tenant {} set to {}", id, status);
        return view(tenant);
    }

    private Tenant find(UUID id) {
        return tenants.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tenant", id));
    }

    private static TenantView view(Tenant t) {
        return new TenantView(t.getId(), t.getName(), t.getSubdomain(), t.getStatus(), t.getPlan().getName());
    }
}
