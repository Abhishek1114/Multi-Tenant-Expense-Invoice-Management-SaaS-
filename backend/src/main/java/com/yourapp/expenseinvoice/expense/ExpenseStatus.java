package com.yourapp.expenseinvoice.expense;

/** DRAFT -> SUBMITTED -> APPROVED | REJECTED; APPROVED -> REIMBURSED. REJECTED and REIMBURSED are terminal. */
public enum ExpenseStatus {
    DRAFT, SUBMITTED, APPROVED, REJECTED, REIMBURSED;

    public boolean canTransitionTo(ExpenseStatus target) {
        return switch (this) {
            case DRAFT -> target == SUBMITTED;
            case SUBMITTED -> target == APPROVED || target == REJECTED;
            case APPROVED -> target == REIMBURSED;
            case REJECTED, REIMBURSED -> false;
        };
    }
}
