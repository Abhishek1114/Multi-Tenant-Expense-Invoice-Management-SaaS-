package com.yourapp.expenseinvoice.customer.dto;

import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(UUID id, String name, String email, String billingAddress,
                               String taxId, Instant createdAt) {
}
