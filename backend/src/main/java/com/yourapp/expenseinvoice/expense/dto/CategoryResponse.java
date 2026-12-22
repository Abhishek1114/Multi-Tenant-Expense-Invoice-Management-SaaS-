package com.yourapp.expenseinvoice.expense.dto;

import java.util.UUID;

public record CategoryResponse(UUID id, String name, boolean active) {
}
