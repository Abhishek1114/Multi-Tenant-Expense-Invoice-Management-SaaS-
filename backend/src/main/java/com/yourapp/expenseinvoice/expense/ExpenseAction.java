package com.yourapp.expenseinvoice.expense;

/** What happened, for the audit trail (an intermediate approval changes no status, so action != status change). */
public enum ExpenseAction { CREATE, UPDATE, SUBMIT, APPROVE_STAGE, APPROVE, REJECT, REIMBURSE, RECEIPT_ATTACHED, RECEIPT_REMOVED }
