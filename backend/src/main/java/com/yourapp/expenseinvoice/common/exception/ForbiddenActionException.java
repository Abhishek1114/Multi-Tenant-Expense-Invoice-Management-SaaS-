package com.yourapp.expenseinvoice.common.exception;

import org.springframework.http.HttpStatus;

/** 403 for business-level permission failures (e.g. approving your own expense) after the caller could see the resource. */
public class ForbiddenActionException extends ApiException {
    public ForbiddenActionException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN_ACTION", message);
    }
}
