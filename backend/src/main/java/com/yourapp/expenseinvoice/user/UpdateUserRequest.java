package com.yourapp.expenseinvoice.user;

/** Both fields optional — PATCH applies whichever is non-null. */
public record UpdateUserRequest(Role role, Boolean enabled) {}