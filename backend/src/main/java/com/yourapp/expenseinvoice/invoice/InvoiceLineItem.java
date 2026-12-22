package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_line_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InvoiceLineItem extends TenantAwareEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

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

    @Column(name = "line_subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineSubtotal;

    @Column(name = "line_tax", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTax;

    InvoiceLineItem(Invoice invoice, int position, LineItemData d) {
        InvoiceCalculator.LineAmounts a = InvoiceCalculator.line(d.quantity(), d.unitPrice(), d.taxRate());
        this.invoice = invoice;
        this.position = position;
        this.description = d.description();
        this.quantity = d.quantity();
        this.unitPrice = d.unitPrice();
        this.taxRate = d.taxRate() == null ? BigDecimal.ZERO : d.taxRate();
        this.lineSubtotal = a.subtotal();
        this.lineTax = a.tax();
    }

    InvoiceCalculator.LineAmounts amounts() {
        return new InvoiceCalculator.LineAmounts(lineSubtotal, lineTax);
    }
}
