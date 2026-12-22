package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approval_step")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApprovalStep extends TenantAwareEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "expense_id", nullable = false, updatable = false)
    private Expense expense;

    @Column(nullable = false)
    private int sequence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApprovalStage stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StepStatus status = StepStatus.PENDING;

    @Column(name = "approver_id")
    private UUID approverId;

    @Column(length = 1000)
    private String comment;

    @Column(name = "decided_at")
    private Instant decidedAt;

    ApprovalStep(Expense expense, int sequence, ApprovalStage stage) {
        this.expense = expense;
        this.sequence = sequence;
        this.stage = stage;
    }

    void decide(UUID approverId, boolean approve, String comment, Instant now) {
        this.status = approve ? StepStatus.APPROVED : StepStatus.REJECTED;
        this.approverId = approverId;
        this.comment = comment;
        this.decidedAt = now;
    }
}
