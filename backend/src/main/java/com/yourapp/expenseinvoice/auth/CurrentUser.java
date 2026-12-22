package com.yourapp.expenseinvoice.auth;

import java.util.UUID;

/** Principal held in the SecurityContext after JWT validation. */
public record CurrentUser(UUID userId, UUID tenantId, String email, String role) {}