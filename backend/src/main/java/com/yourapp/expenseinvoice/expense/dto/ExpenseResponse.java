package com.yourapp.expenseinvoice.expense.dto;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.expense.ApprovalStage;
import com.yourapp.expenseinvoice.expense.ExpenseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ExpenseResponse(UUID id, UUID submittedById, UUID categoryId, String categoryName,
                              BigDecimal amount, String currency, LocalDate expenseDate, String description,
                              ExpenseStatus status, ApprovalStage currentStage, UUID managerId,
                              Instant submittedAt, Instant decidedAt, Instant reimbursedAt, String reimbursementReference,
                              boolean hasReceipt, String receiptFilename, String receiptContentType, Long receiptSize,
                              Long version, List<ApprovalStepResponse> steps) {
    public ExpenseResponse {
        amount = Money.display(amount);
    }
}
