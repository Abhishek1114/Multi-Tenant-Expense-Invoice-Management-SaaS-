package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.user.Role;

import java.util.UUID;

/** Who is acting. Built from the JWT principal in controllers only; services and tests use it directly. */
public record Actor(UUID userId, Role role) {
}
