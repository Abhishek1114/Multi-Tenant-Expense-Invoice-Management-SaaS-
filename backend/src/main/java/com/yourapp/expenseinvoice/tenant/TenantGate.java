package com.yourapp.expenseinvoice.tenant;

/** What the request guard needs to know about a tenant. */
public record TenantGate(TenantStatus status, String planName) {}
