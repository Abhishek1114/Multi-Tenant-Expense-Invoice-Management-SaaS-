package com.yourapp.expenseinvoice.expense;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.UUID;

/** Role-aware listing. Must stay consistent with ApprovalPolicy.canView (a test compares them). */
final class ExpenseSpecifications {
    private ExpenseSpecifications() {}

    static Specification<Expense> visibleTo(Actor a) {
        return (root, q, cb) -> {
            Predicate own = cb.equal(root.get("submittedBy"), a.userId());
            Predicate submitted = cb.notEqual(root.get("status"), ExpenseStatus.DRAFT);
            return switch (a.role()) {
                case ADMIN, FINANCE -> cb.or(own, submitted);
                case MANAGER -> cb.or(own, cb.and(submitted, cb.equal(root.get("managerId"), a.userId())));
                case EMPLOYEE -> own;
            };
        };
    }

    /** Expenses this actor could approve or reject right now (never their own). */
    static Specification<Expense> pendingFor(Actor a) {
        return (root, q, cb) -> {
            Predicate base = cb.and(cb.equal(root.get("status"), ExpenseStatus.SUBMITTED),
                    cb.notEqual(root.get("submittedBy"), a.userId()));
            return switch (a.role()) {
                case ADMIN -> base;
                case FINANCE -> cb.and(base, cb.equal(root.get("currentStage"), ApprovalStage.FINANCE));
                case MANAGER -> cb.and(base, cb.equal(root.get("currentStage"), ApprovalStage.MANAGER),
                        cb.equal(root.get("managerId"), a.userId()));
                case EMPLOYEE -> cb.disjunction();
            };
        };
    }

    static Specification<Expense> status(ExpenseStatus s) {
        return (root, q, cb) -> s == null ? null : cb.equal(root.get("status"), s);
    }

    static Specification<Expense> category(UUID id) {
        return (root, q, cb) -> id == null ? null : cb.equal(root.get("category").get("id"), id);
    }

    static Specification<Expense> submittedBy(UUID id) {
        return (root, q, cb) -> id == null ? null : cb.equal(root.get("submittedBy"), id);
    }

    static Specification<Expense> dateFrom(LocalDate d) {
        return (root, q, cb) -> d == null ? null : cb.greaterThanOrEqualTo(root.<LocalDate>get("expenseDate"), d);
    }

    static Specification<Expense> dateTo(LocalDate d) {
        return (root, q, cb) -> d == null ? null : cb.lessThanOrEqualTo(root.<LocalDate>get("expenseDate"), d);
    }
}
