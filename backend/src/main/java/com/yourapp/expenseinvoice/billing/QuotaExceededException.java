package com.yourapp.expenseinvoice.billing;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import org.springframework.http.HttpStatus;

/** 402: the plan limit is reached (a role problem is 403, a rate limit is 429). */
public class QuotaExceededException extends ApiException {
    public QuotaExceededException(String message) {
        super(HttpStatus.PAYMENT_REQUIRED, "QUOTA_EXCEEDED", message);
    }
}
