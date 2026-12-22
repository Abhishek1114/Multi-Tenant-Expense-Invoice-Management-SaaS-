package com.yourapp.expenseinvoice.expense.dto;

import jakarta.validation.constraints.Size;

public record ReimburseRequest(@Size(max = 100) String reference) {
}
