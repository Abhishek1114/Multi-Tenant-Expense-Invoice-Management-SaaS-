package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException;
import com.yourapp.expenseinvoice.customer.Customer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.yourapp.expenseinvoice.invoice.InvoiceStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure domain tests: no Spring, no database. */
class InvoiceStatusTest {

    private static Invoice invoice(String unitPrice) {
        return new Invoice(new Customer(), "INV-0001", LocalDate.now(), LocalDate.now().plusDays(30), "USD", null,
                List.of(new LineItemData("Work", BigDecimal.ONE, new BigDecimal(unitPrice), BigDecimal.ZERO)));
    }

    @Test
    void transitionTable() {
        assertThat(DRAFT.canTransitionTo(SENT)).isTrue();
        assertThat(DRAFT.canTransitionTo(PAID)).isFalse();
        assertThat(DRAFT.canTransitionTo(PARTIALLY_PAID)).isFalse();
        assertThat(SENT.canTransitionTo(VOID)).isTrue();
        assertThat(SENT.canTransitionTo(DRAFT)).isFalse();
        assertThat(PARTIALLY_PAID.canTransitionTo(VOID)).isFalse();
        for (InvoiceStatus s : InvoiceStatus.values()) {
            assertThat(PAID.canTransitionTo(s)).isFalse();
            assertThat(VOID.canTransitionTo(s)).isFalse();
        }
    }

    @Test
    void partialThenFullPayment() {
        Invoice i = invoice("100.00");
        i.send();
        i.applyPayment(new BigDecimal("40.00"));
        assertThat(i.getStatus()).isEqualTo(PARTIALLY_PAID);
        assertThat(i.getBalanceDue()).isEqualByComparingTo("60.00");
        i.applyPayment(new BigDecimal("60.00"));
        assertThat(i.getStatus()).isEqualTo(PAID);
        assertThat(i.getBalanceDue()).isEqualByComparingTo("0");
    }

    @Test
    void overpaymentRejected_andStateUnchanged() {
        Invoice i = invoice("100.00");
        i.send();
        assertThatThrownBy(() -> i.applyPayment(new BigDecimal("100.01"))).isInstanceOf(BusinessRuleException.class);
        assertThat(i.getStatus()).isEqualTo(SENT);
        assertThat(i.getAmountPaid()).isEqualByComparingTo("0");
    }

    @Test
    void illegalActionsGive409() {
        Invoice draft = invoice("10.00");
        assertThatThrownBy(() -> draft.applyPayment(BigDecimal.ONE)).isInstanceOf(InvalidStateTransitionException.class);
        draft.send();
        assertThatThrownBy(draft::send).isInstanceOf(InvalidStateTransitionException.class);
        draft.applyPayment(BigDecimal.ONE);
        assertThatThrownBy(draft::voidInvoice).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> draft.updateDraft(new Customer(), LocalDate.now(), LocalDate.now(), "USD", null, List.of()))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void zeroTotalCannotBeSent() {
        assertThatThrownBy(() -> invoice("0.00").send()).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void overdueIsDerivedOnlyForOpenInvoices() {
        Invoice i = invoice("10.00");
        LocalDate later = LocalDate.now().plusDays(31);
        assertThat(i.isOverdue(later)).isFalse();      // DRAFT is never overdue
        i.send();
        assertThat(i.isOverdue(later)).isTrue();
        assertThat(i.isOverdue(LocalDate.now())).isFalse();
        i.applyPayment(new BigDecimal("10.00"));
        assertThat(i.isOverdue(later)).isFalse();      // PAID
    }
}
