package com.yourapp.expenseinvoice.common.exception;

import org.springframework.http.HttpStatus;

/** 422: request is well-formed but violates a business rule (e.g. overpayment). */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE_VIOLATION", message);
    }
}
