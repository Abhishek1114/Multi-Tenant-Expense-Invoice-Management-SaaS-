package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.ForbiddenActionException;
import com.yourapp.expenseinvoice.user.Role;

/**
 * Pure rules (no Spring, no DB):
 *  - Visibility: own expenses always; others' only after submission (drafts are private), and then
 *    ADMIN/FINANCE see all, a MANAGER sees their direct reports'. Not visible == 404, never 403.
 *  - Deciding: never your own expense; MANAGER stage = the submitter's manager (or ADMIN override);
 *    FINANCE stage = FINANCE or ADMIN.
 */
public final class ApprovalPolicy {

    private ApprovalPolicy() {}

    public static boolean isOwner(Expense e, Actor a) {
        return e.getSubmittedBy().equals(a.userId());
    }

    public static boolean canView(Expense e, Actor a) {
        if (isOwner(e, a)) return true;
        if (e.getStatus() == ExpenseStatus.DRAFT) return false;
        return switch (a.role()) {
            case ADMIN, FINANCE -> true;
            case MANAGER -> a.userId().equals(e.getManagerId());
            case EMPLOYEE -> false;
        };
    }

    public static void requireOwner(Expense e, Actor a, String action) {
        if (!isOwner(e, a)) {
            throw new ForbiddenActionException("Only the submitter can " + action + " this expense");
        }
    }

    public static void requireMayDecide(Expense e, Actor a) {
        if (isOwner(e, a)) {
            throw new ForbiddenActionException("You cannot approve or reject your own expense");
        }
        ApprovalStage stage = e.getCurrentStage();
        boolean eligible = switch (stage) {
            case MANAGER -> a.role() == Role.ADMIN || (a.role() == Role.MANAGER && a.userId().equals(e.getManagerId()));
            case FINANCE -> a.role() == Role.FINANCE || a.role() == Role.ADMIN;
        };
        if (!eligible) {
            throw new ForbiddenActionException("You are not an eligible approver for the " + stage + " stage");
        }
    }

    public static void requireMayReimburse(Expense e, Actor a) {
        if (a.role() != Role.ADMIN && a.role() != Role.FINANCE) {
            throw new ForbiddenActionException("Only FINANCE or ADMIN can reimburse expenses");
        }
        if (isOwner(e, a)) {
            throw new ForbiddenActionException("You cannot reimburse your own expense");
        }
    }
}
