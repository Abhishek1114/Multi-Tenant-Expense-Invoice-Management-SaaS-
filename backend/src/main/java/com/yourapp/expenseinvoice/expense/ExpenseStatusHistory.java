package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Append-only audit trail: one row per action on an expense. */
@Entity
@Table(name = "expense_status_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExpenseStatusHistory extends TenantAwareEntity {

    @Column(name = "expense_id", nullable = false, updatable = false)
    private UUID expenseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private ExpenseAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", updatable = false, length = 20)
    private ExpenseStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, updatable = false, length = 20)
    private ExpenseStatus toStatus;

    @Column(name = "actor_id", nullable = false, updatable = false)
    private UUID actorId;

    @Column(length = 1000, updatable = false)
    private String comment;

    public ExpenseStatusHistory(UUID expenseId, ExpenseAction action, ExpenseStatus from, ExpenseStatus to,
                                UUID actorId, String comment) {
        this.expenseId = expenseId;
        this.action = action;
        this.fromStatus = from;
        this.toStatus = to;
        this.actorId = actorId;
        this.comment = comment;
    }
}
