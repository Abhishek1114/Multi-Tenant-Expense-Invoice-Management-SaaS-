package com.yourapp.expenseinvoice.billing;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.ratelimit.RateLimitProperties;
import com.yourapp.expenseinvoice.tenant.Tenant;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingService {

    public record PlanView(UUID tenantId, String plan, BigDecimal price, String currency,
                           int maxUsers, int maxInvoicesPerMonth, int maxStorageMb, int requestsPerMinute) {}

    public record Meter(long used, long limit) {}

    public record UsageView(String plan, String month, Meter users, Meter invoicesThisMonth,
                            Meter storageBytes, List<String> overLimit) {}

    private final TenantRepository tenants;
    private final PlanRepository plans;
    private final QuotaService quota;
    private final PaymentGateway payments;
    private final RateLimitProperties rateLimits;

    @Transactional(readOnly = true)
    public PlanView currentPlan() {
        Tenant tenant = currentTenant();
        Plan plan = tenant.getPlan();
        return new PlanView(tenant.getId(), plan.getName(), plan.getPrice(), plan.getCurrency(),
                plan.getMaxUsers(), plan.getMaxInvoicesPerMonth(), plan.getMaxStorageMb(),
                rateLimits.limitFor(plan.getName()));
    }

    @Transactional(readOnly = true)
    public UsageView usage() {
        UUID tenant = TenantContext.require();
        QuotaService.Limits limits = quota.limits(tenant);
        YearMonth month = quota.currentMonth();
        Meter users = new Meter(quota.activeUsers(tenant), limits.maxUsers());
        Meter invoices = new Meter(quota.invoicesIn(tenant, month), limits.maxInvoicesPerMonth());
        Meter storage = new Meter(quota.storageBytes(tenant), limits.maxStorageBytes());
        List<String> over = new ArrayList<>();
        if (users.used() > users.limit()) over.add("USERS");
        if (invoices.used() > invoices.limit()) over.add("INVOICES");
        if (storage.used() > storage.limit()) over.add("STORAGE");
        return new UsageView(limits.plan(), month.toString(), users, invoices, storage, over);
    }

    /** Downgrades are allowed even above the new limits: data is kept, only new items are blocked. */
    @Transactional
    public UsageView changePlan(String planName, String paymentToken) {
        Tenant tenant = currentTenant();
        Plan target = plans.findByName(planName)
                .orElseThrow(() -> new BusinessRuleException("Unknown plan: " + planName));
        if (!target.getName().equals(tenant.getPlan().getName())) {
            if (target.getPrice().signum() > 0
                    && !payments.charge(paymentToken, target.getPrice(), target.getCurrency())) {
                throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "PAYMENT_DECLINED", "Payment was declined");
            }
            tenant.setPlan(target);
            tenants.flush();
        }
        return usage();
    }

    private Tenant currentTenant() {
        return tenants.findById(TenantContext.require()).orElseThrow();
    }
}
