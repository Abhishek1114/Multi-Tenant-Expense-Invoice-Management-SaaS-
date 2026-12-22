package com.yourapp.expenseinvoice.common.exception;

import org.springframework.http.HttpStatus;

/** 404. Also used for cross-tenant access: never reveal that another tenant's record exists. */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }

    public ResourceNotFoundException(String entity, Object id) {
        this(entity + " not found: " + id);
    }
}
