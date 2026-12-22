package com.yourapp.expenseinvoice.expense.dto;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.expense.ApprovalStage;
import com.yourapp.expenseinvoice.expense.ExpenseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** List view: no steps, so listing never triggers N+1 loads. */
public record ExpenseSummaryResponse(UUID id, UUID submittedById, String categoryName, BigDecimal amount,
                                     String currency, LocalDate expenseDate, ExpenseStatus status,
                                     ApprovalStage currentStage, Instant submittedAt, boolean hasReceipt) {
    public ExpenseSummaryResponse {
        amount = Money.display(amount);
    }
}
