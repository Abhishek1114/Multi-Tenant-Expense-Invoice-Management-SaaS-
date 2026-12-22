package com.yourapp.expenseinvoice.common.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Base class for expected, client-facing errors. Mapped to RFC 7807 by GlobalExceptionHandler. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
