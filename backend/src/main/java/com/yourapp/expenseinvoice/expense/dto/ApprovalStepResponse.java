package com.yourapp.expenseinvoice.expense.dto;

import com.yourapp.expenseinvoice.expense.ApprovalStage;
import com.yourapp.expenseinvoice.expense.StepStatus;

import java.time.Instant;
import java.util.UUID;

public record ApprovalStepResponse(int sequence, ApprovalStage stage, StepStatus status,
                                   UUID approverId, String comment, Instant decidedAt) {
}
