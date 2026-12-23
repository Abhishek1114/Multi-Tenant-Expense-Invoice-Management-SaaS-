package com.yourapp.expenseinvoice.invoice.recurring;

import java.math.BigDecimal;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recurring_invoice_line")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecurringInvoiceLine extends TenantAwareEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recurring_invoice_id", nullable = false, updatable = false)
    private RecurringInvoice recurringInvoice;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate;

    RecurringInvoiceLine(RecurringInvoice parent, int position, LineItemRequest r) {
        this.recurringInvoice = parent;
        this.position = position;
        this.description = r.description();
        this.quantity = r.quantity();
        this.unitPrice = r.unitPrice();
        this.taxRate = r.taxRate() == null ? BigDecimal.ZERO : r.taxRate();
    }
}
