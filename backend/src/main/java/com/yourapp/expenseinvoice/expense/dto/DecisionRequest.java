package com.yourapp.expenseinvoice.expense.dto;

import jakarta.validation.constraints.Size;

/** Comment is optional on approve, mandatory on reject (enforced in the service). */
public record DecisionRequest(@Size(max = 1000) String comment) {
}
