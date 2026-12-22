package com.yourapp.expenseinvoice.tenant;

import org.slf4j.MDC;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Holds the tenant of the work running on the current thread.
 *
 * Rules:
 *  - populated by TenantContextFilter (HTTP) or runAs/callAs (jobs, async, pre-auth flows)
 *  - ALWAYS cleared in finally; runAs/callAs restore the previous value (safe to nest)
 *  - Hibernate reads it when a Session is opened, i.e. when a transaction BEGINS.
 *    Therefore set the context BEFORE entering a @Transactional boundary, never inside it.
 */
public final class TenantContext {

    /** Fail-closed value used by the Hibernate resolver when no tenant is set. Never a real tenant. */
    public static final UUID NO_TENANT = new UUID(0L, 0L);

    private static final String MDC_KEY = "tenantId";
    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static UUID require() {
        UUID id = CURRENT.get();
        if (id == null) {
            throw new MissingTenantContextException();
        }
        return id;
    }

    public static void set(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        if (NO_TENANT.equals(tenantId)) {
            throw new IllegalArgumentException("NO_TENANT is reserved and cannot be set");
        }
        CURRENT.set(tenantId);
        MDC.put(MDC_KEY, tenantId.toString());
    }

    public static void clear() {
        CURRENT.remove();
        MDC.remove(MDC_KEY);
    }

    public static void runAs(UUID tenantId, Runnable action) {
        callAs(tenantId, () -> {
            action.run();
            return null;
        });
    }

    public static <T> T callAs(UUID tenantId, Supplier<T> action) {
        UUID previous = CURRENT.get();
        set(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                clear();
            } else {
                set(previous);
            }
        }
    }

    /** Captures the caller's tenant and re-applies it when the task runs on another thread. */
    public static Runnable wrap(Runnable task) {
        UUID captured = CURRENT.get();
        return captured == null ? task : () -> runAs(captured, task);
    }
}
