package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends TenantAwareEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "paid_at", nullable = false, updatable = false)
    private Instant paidAt;

    @Column(length = 100, updatable = false)
    private String reference;

    public Payment(Invoice invoice, BigDecimal amount, PaymentMethod method, Instant paidAt, String reference) {
        this.invoice = invoice;
        this.amount = amount;
        this.method = method;
        this.paidAt = paidAt;
        this.reference = reference;
    }
}
