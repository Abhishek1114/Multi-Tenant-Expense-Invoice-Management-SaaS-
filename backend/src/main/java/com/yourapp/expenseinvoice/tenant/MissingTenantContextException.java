package com.yourapp.expenseinvoice.tenant;

/** Thrown when code that requires a tenant runs without one (e.g. an un-wrapped async task). */
public class MissingTenantContextException extends IllegalStateException {
    public MissingTenantContextException() {
        super("No tenant in TenantContext. Wrap the work in TenantContext.runAs(..) / callAs(..) "
            + "or run it on the tenant-aware executor.");
    }
}
