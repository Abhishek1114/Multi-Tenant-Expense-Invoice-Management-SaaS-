package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.InvalidStateTransitionException;
import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import com.yourapp.expenseinvoice.customer.Customer;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Aggregate root. All state changes go through the methods below so the state machine
 * and the money rules cannot be bypassed. Concurrent edits are guarded by the inherited @Version.
 */
@Entity
@Table(name = "invoice")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Invoice extends TenantAwareEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(nullable = false, updatable = false, length = 32)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvoiceStatus status = InvoiceStatus.DRAFT;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = Money.ZERO;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal tax = Money.ZERO;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal total = Money.ZERO;

    @Column(name = "amount_paid", nullable = false, precision = 19, scale = 4)
    private BigDecimal amountPaid = Money.ZERO;

    private String notes;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<InvoiceLineItem> lineItems = new ArrayList<>();

    public Invoice(Customer customer, String number, LocalDate issueDate, LocalDate dueDate,
                   String currency, String notes, List<LineItemData> lines) {
        this.number = number;
        applyHeader(customer, issueDate, dueDate, currency, notes);
        replaceLines(lines);
    }

    // ---- editing (DRAFT only) ----

    public void updateDraft(Customer customer, LocalDate issueDate, LocalDate dueDate,
                            String currency, String notes, List<LineItemData> lines) {
        if (status != InvoiceStatus.DRAFT) {
            throw new InvalidStateTransitionException("Only DRAFT invoices can be edited (status is " + status + ")");
        }
        applyHeader(customer, issueDate, dueDate, currency, notes);
        replaceLines(lines);
    }

    private void applyHeader(Customer customer, LocalDate issueDate, LocalDate dueDate, String currency, String notes) {
        if (dueDate.isBefore(issueDate)) {
            throw new BusinessRuleException("dueDate must not be before issueDate");
        }
        this.customer = customer;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.currency = currency;
        this.notes = notes;
    }

    private void replaceLines(List<LineItemData> data) {
        lineItems.clear();
        int pos = 1;
        for (LineItemData d : data) {
            lineItems.add(new InvoiceLineItem(this, pos++, d));
        }
        InvoiceCalculator.Totals t = InvoiceCalculator.totals(
                lineItems.stream().map(InvoiceLineItem::amounts).toList());
        this.subtotal = t.subtotal();
        this.tax = t.tax();
        this.total = t.total();
    }

    // ---- state machine ----

    public void send() {
        if (total.signum() <= 0) {
            throw new BusinessRuleException("An invoice with a zero total cannot be sent");
        }
        transitionTo(InvoiceStatus.SENT);
    }

    public void voidInvoice() {
        transitionTo(InvoiceStatus.VOID);
    }

    /** Applies a payment (already validated as > 0, 2 dp) and moves status to PARTIALLY_PAID / PAID. */
    public void applyPayment(BigDecimal amount) {
        if (!status.acceptsPayments()) {
            throw new InvalidStateTransitionException("Cannot record a payment on a " + status + " invoice");
        }
        if (amount.compareTo(getBalanceDue()) > 0) {
            throw new BusinessRuleException("Payment of " + amount + " exceeds balance due of " + getBalanceDue());
        }
        this.amountPaid = amountPaid.add(amount);
        transitionTo(amountPaid.compareTo(total) == 0 ? InvoiceStatus.PAID : InvoiceStatus.PARTIALLY_PAID);
    }

    private void transitionTo(InvoiceStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException("Invoice", status.name(), target.name());
        }
        this.status = target;
    }

    // ---- derived values ----

    public BigDecimal getBalanceDue() {
        return total.subtract(amountPaid);
    }

    public boolean isOverdue(LocalDate today) {
        return status.acceptsPayments() && dueDate.isBefore(today);
    }
}
