package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Aggregate root. Every state change goes through the methods below, so the state machine and the
 * approval rules cannot be bypassed by a service or controller.
 */
@Entity
@Table(name = "expense")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Expense extends TenantAwareEntity {

    @Column(name = "submitted_by", nullable = false, updatable = false)
    private UUID submittedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private ExpenseCategory category;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseStatus status = ExpenseStatus.DRAFT;

    /** Submitter's manager at submission time (snapshot, so later reassignment does not reroute old expenses). */
    @Column(name = "manager_id")
    private UUID managerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", length = 20)
    private ApprovalStage currentStage;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "reimbursed_at")
    private Instant reimbursedAt;

    @Column(name = "reimbursement_reference", length = 100)
    private String reimbursementReference;

    @Column(name = "receipt_key", length = 300)
    private String receiptKey;

    @Column(name = "receipt_filename", length = 200)
    private String receiptFilename;

    @Column(name = "receipt_content_type", length = 100)
    private String receiptContentType;

    @Column(name = "receipt_size")
    private Long receiptSize;

    @OneToMany(mappedBy = "expense", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sequence ASC")
    private List<ApprovalStep> steps = new ArrayList<>();

    public Expense(UUID submittedBy, ExpenseCategory category, BigDecimal amount, String currency,
                   LocalDate expenseDate, String description) {
        this.submittedBy = submittedBy;
        this.category = category;
        this.amount = amount;
        this.currency = currency;
        this.expenseDate = expenseDate;
        this.description = description;
    }

    // ---- drafting ----

    public void updateDraft(ExpenseCategory category, BigDecimal amount, String currency,
                            LocalDate expenseDate, String description) {
        requireDraft("edited");
        this.category = category;
        this.amount = amount;
        this.currency = currency;
        this.expenseDate = expenseDate;
        this.description = description;
    }

    public void attachReceipt(String key, String filename, String contentType, long size) {
        requireDraft("changed (receipts can only be attached to a DRAFT)");
        this.receiptKey = key;
        this.receiptFilename = filename;
        this.receiptContentType = contentType;
        this.receiptSize = size;
    }

    public void clearReceipt() {
        requireDraft("changed (receipts can only be removed from a DRAFT)");
        this.receiptKey = null;
        this.receiptFilename = null;
        this.receiptContentType = null;
        this.receiptSize = null;
    }

    public boolean hasReceipt() {
        return receiptKey != null;
    }

    // ---- workflow ----

    /**
     * Builds the approval chain: a MANAGER step if the submitter has a manager, plus a FINANCE step when
     * there is no manager or the amount is above the threshold. Above the threshold a receipt is mandatory.
     */
    public void submit(UUID managerId, BigDecimal threshold, Instant now) {
        if (status != ExpenseStatus.DRAFT) {
            throw new InvalidStateTransitionException("Expense", status.name(), ExpenseStatus.SUBMITTED.name());
        }
        boolean aboveThreshold = amount.compareTo(threshold) > 0;
        if (aboveThreshold && !hasReceipt()) {
            throw new BusinessRuleException("A receipt is required for expenses above " + threshold);
        }
        this.managerId = managerId;
        int seq = 1;
        if (managerId != null) {
            steps.add(new ApprovalStep(this, seq++, ApprovalStage.MANAGER));
        }
        if (managerId == null || aboveThreshold) {
            steps.add(new ApprovalStep(this, seq, ApprovalStage.FINANCE));
        }
        this.currentStage = steps.get(0).getStage();
        this.submittedAt = now;
        this.status = ExpenseStatus.SUBMITTED;
    }

    /** Decides the current (first pending) step. Authorization is checked by ApprovalPolicy before this. */
    public void decide(UUID approverId, boolean approve, String comment, Instant now) {
        if (status != ExpenseStatus.SUBMITTED) {
            throw new InvalidStateTransitionException("Expense is " + status + " and cannot be approved or rejected");
        }
        ApprovalStep step = pendingStep();
        step.decide(approverId, approve, comment, now);
        if (!approve) {
            finish(ExpenseStatus.REJECTED, now);
            return;
        }
        ApprovalStep next = steps.stream().filter(s -> s.getStatus() == StepStatus.PENDING).findFirst().orElse(null);
        if (next == null) {
            finish(ExpenseStatus.APPROVED, now);
        } else {
            this.currentStage = next.getStage();
        }
    }

    public void reimburse(String reference, Instant now) {
        if (!status.canTransitionTo(ExpenseStatus.REIMBURSED)) {
            throw new InvalidStateTransitionException("Expense", status.name(), ExpenseStatus.REIMBURSED.name());
        }
        this.status = ExpenseStatus.REIMBURSED;
        this.reimbursedAt = now;
        this.reimbursementReference = reference;
    }

    /** True when the last decision finished the workflow (status moved), false for an intermediate approval. */
    public boolean isDecided() {
        return status == ExpenseStatus.APPROVED || status == ExpenseStatus.REJECTED;
    }

    private ApprovalStep pendingStep() {
        return steps.stream().filter(s -> s.getStatus() == StepStatus.PENDING).findFirst()
                .orElseThrow(() -> new IllegalStateException("SUBMITTED expense without a pending step"));
    }

    private void finish(ExpenseStatus target, Instant now) {
        this.status = target;
        this.currentStage = null;
        this.decidedAt = now;
    }

    private void requireDraft(String what) {
        if (status != ExpenseStatus.DRAFT) {
            throw new ConflictException("Expense cannot be " + what + " once it is " + status);
        }
    }
}
