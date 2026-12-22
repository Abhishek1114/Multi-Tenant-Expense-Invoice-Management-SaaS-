package com.yourapp.expenseinvoice.expense.dto;

import com.yourapp.expenseinvoice.expense.ExpenseAction;
import com.yourapp.expenseinvoice.expense.ExpenseStatus;

import java.time.Instant;
import java.util.UUID;

public record HistoryResponse(ExpenseAction action, ExpenseStatus fromStatus, ExpenseStatus toStatus,
                              UUID actorId, String comment, Instant at) {
}
