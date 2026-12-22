package com.yourapp.expenseinvoice.common.exception;

import org.springframework.http.HttpStatus;

/** 409: duplicate, stale version, or state-machine transition not allowed from current state. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }
}
