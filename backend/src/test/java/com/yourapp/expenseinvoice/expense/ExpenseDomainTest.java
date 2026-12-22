package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.ForbiddenActionException;
import com.yourapp.expenseinvoice.user.Role;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure domain/policy tests: no Spring, no database. */
class ExpenseDomainTest {

    static final BigDecimal THRESHOLD = new BigDecimal("1000.00");
    final UUID employee = UUID.randomUUID();
    final UUID manager = UUID.randomUUID();
    final UUID finance = UUID.randomUUID();
    final UUID admin = UUID.randomUUID();

    private Expense draft(String amount) {
        return new Expense(employee, new ExpenseCategory(), new BigDecimal(amount), "USD", LocalDate.now(), "lunch");
    }

    @Test
    void statusTable() {
        assertThat(ExpenseStatus.DRAFT.canTransitionTo(ExpenseStatus.SUBMITTED)).isTrue();
        assertThat(ExpenseStatus.DRAFT.canTransitionTo(ExpenseStatus.APPROVED)).isFalse();
        assertThat(ExpenseStatus.SUBMITTED.canTransitionTo(ExpenseStatus.REIMBURSED)).isFalse();
        assertThat(ExpenseStatus.APPROVED.canTransitionTo(ExpenseStatus.REIMBURSED)).isTrue();
        for (ExpenseStatus s : ExpenseStatus.values()) {
            assertThat(ExpenseStatus.REJECTED.canTransitionTo(s)).isFalse();
            assertThat(ExpenseStatus.REIMBURSED.canTransitionTo(s)).isFalse();
        }
    }

    @Test
    void smallExpenseWithManager_needsOnlyManagerStep() {
        Expense e = draft("100.00");
        e.submit(manager, THRESHOLD, Instant.now());
        assertThat(e.getSteps()).extracting(ApprovalStep::getStage).containsExactly(ApprovalStage.MANAGER);
        assertThat(e.getCurrentStage()).isEqualTo(ApprovalStage.MANAGER);
        e.decide(manager, true, null, Instant.now());
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.APPROVED);
        assertThat(e.getCurrentStage()).isNull();
    }

    @Test
    void aboveThreshold_addsFinanceStep_andNeedsReceipt() {
        Expense e = draft("1500.00");
        assertThatThrownBy(() -> e.submit(manager, THRESHOLD, Instant.now())).isInstanceOf(BusinessRuleException.class);
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.DRAFT);          // failed submit changed nothing
        assertThat(e.getSteps()).isEmpty();
        e.attachReceipt("k", "r.pdf", "application/pdf", 10);
        e.submit(manager, THRESHOLD, Instant.now());
        assertThat(e.getSteps()).extracting(ApprovalStep::getStage)
                .containsExactly(ApprovalStage.MANAGER, ApprovalStage.FINANCE);
        e.decide(manager, true, "ok", Instant.now());
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.SUBMITTED);       // still waiting for FINANCE
        assertThat(e.getCurrentStage()).isEqualTo(ApprovalStage.FINANCE);
        e.decide(finance, true, null, Instant.now());
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.APPROVED);
    }

    @Test
    void exactlyAtThreshold_doesNotNeedFinance() {
        Expense e = draft("1000.00");
        e.submit(manager, THRESHOLD, Instant.now());
        assertThat(e.getSteps()).hasSize(1);
    }

    @Test
    void noManager_goesStraightToFinance() {
        Expense e = draft("20.00");
        e.submit(null, THRESHOLD, Instant.now());
        assertThat(e.getSteps()).extracting(ApprovalStep::getStage).containsExactly(ApprovalStage.FINANCE);
    }

    @Test
    void rejectionIsTerminal() {
        Expense e = draft("20.00");
        e.submit(manager, THRESHOLD, Instant.now());
        e.decide(manager, false, "no receipt", Instant.now());
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.REJECTED);
        assertThatThrownBy(() -> e.decide(manager, true, null, Instant.now())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> e.reimburse("x", Instant.now())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> e.submit(manager, THRESHOLD, Instant.now())).isInstanceOf(ConflictException.class);
    }

    @Test
    void editingAndReceiptsOnlyInDraft() {
        Expense e = draft("20.00");
        e.submit(manager, THRESHOLD, Instant.now());
        assertThatThrownBy(() -> e.updateDraft(new ExpenseCategory(), BigDecimal.ONE, "USD", LocalDate.now(), null))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> e.attachReceipt("k", "f", "application/pdf", 1)).isInstanceOf(ConflictException.class);
    }

    @Test
    void reimburseOnlyWhenApproved() {
        Expense e = draft("20.00");
        assertThatThrownBy(() -> e.reimburse("x", Instant.now())).isInstanceOf(ConflictException.class);
        e.submit(manager, THRESHOLD, Instant.now());
        e.decide(manager, true, null, Instant.now());
        e.reimburse("REF-1", Instant.now());
        assertThat(e.getStatus()).isEqualTo(ExpenseStatus.REIMBURSED);
        assertThat(e.getReimbursementReference()).isEqualTo("REF-1");
    }

    // ---- policy ----

    private Expense submitted(String amount, UUID mgr) {
        Expense e = draft(amount);
        e.submit(mgr, THRESHOLD, Instant.now());
        return e;
    }

    @Test
    void selfApprovalIsForbiddenForEveryRole() {
        Expense e = submitted("20.00", manager);
        for (Role r : Role.values()) {
            assertThatThrownBy(() -> ApprovalPolicy.requireMayDecide(e, new Actor(employee, r)))
                    .isInstanceOf(ForbiddenActionException.class).hasMessageContaining("own expense");
        }
    }

    @Test
    void managerStage_onlyTheSubmittersManagerOrAdmin() {
        Expense e = submitted("20.00", manager);
        ApprovalPolicy.requireMayDecide(e, new Actor(manager, Role.MANAGER));
        ApprovalPolicy.requireMayDecide(e, new Actor(admin, Role.ADMIN));
        assertThatThrownBy(() -> ApprovalPolicy.requireMayDecide(e, new Actor(UUID.randomUUID(), Role.MANAGER)))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatThrownBy(() -> ApprovalPolicy.requireMayDecide(e, new Actor(finance, Role.FINANCE)))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatThrownBy(() -> ApprovalPolicy.requireMayDecide(e, new Actor(UUID.randomUUID(), Role.EMPLOYEE)))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void financeStage_onlyFinanceOrAdmin() {
        Expense e = submitted("20.00", null);
        ApprovalPolicy.requireMayDecide(e, new Actor(finance, Role.FINANCE));
        ApprovalPolicy.requireMayDecide(e, new Actor(admin, Role.ADMIN));
        assertThatThrownBy(() -> ApprovalPolicy.requireMayDecide(e, new Actor(manager, Role.MANAGER)))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void visibility() {
        Expense e = draft("20.00");
        assertThat(ApprovalPolicy.canView(e, new Actor(employee, Role.EMPLOYEE))).isTrue();
        assertThat(ApprovalPolicy.canView(e, new Actor(admin, Role.ADMIN))).isFalse();     // drafts are private
        e.submit(manager, THRESHOLD, Instant.now());
        assertThat(ApprovalPolicy.canView(e, new Actor(admin, Role.ADMIN))).isTrue();
        assertThat(ApprovalPolicy.canView(e, new Actor(finance, Role.FINANCE))).isTrue();
        assertThat(ApprovalPolicy.canView(e, new Actor(manager, Role.MANAGER))).isTrue();
        assertThat(ApprovalPolicy.canView(e, new Actor(UUID.randomUUID(), Role.MANAGER))).isFalse();
        assertThat(ApprovalPolicy.canView(e, new Actor(UUID.randomUUID(), Role.EMPLOYEE))).isFalse();
    }

    @Test
    void reimbursePolicy() {
        Expense e = draft("20.00");
        assertThatThrownBy(() -> ApprovalPolicy.requireMayReimburse(e, new Actor(manager, Role.MANAGER)))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatThrownBy(() -> ApprovalPolicy.requireMayReimburse(e, new Actor(employee, Role.FINANCE)))
                .isInstanceOf(ForbiddenActionException.class);   // finance user reimbursing own expense
        ApprovalPolicy.requireMayReimburse(e, new Actor(finance, Role.FINANCE));
    }
}
