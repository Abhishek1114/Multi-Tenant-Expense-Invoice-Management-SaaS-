package com.yourapp.expenseinvoice.tenant;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import org.springframework.http.HttpStatus;

public class TenantSuspendedException extends ApiException {
    public TenantSuspendedException() {
        super(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "This account is suspended");
    }
}
