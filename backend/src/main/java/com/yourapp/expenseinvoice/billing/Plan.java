package com.yourapp.expenseinvoice.billing;

import java.math.BigDecimal;

import com.yourapp.expenseinvoice.common.entity.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Limits are enforced by QuotaService. */
@Getter
@Setter
@Entity
@Table(name = "plan")
@NoArgsConstructor
public class Plan extends BaseEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String name; // FREE / PRO / ENTERPRISE

    @Column(name = "max_users", nullable = false)
    private int maxUsers;

    @Column(name = "max_invoices_per_month", nullable = false)
    private int maxInvoicesPerMonth;

    @Column(name = "max_storage_mb", nullable = false)
    private int maxStorageMb;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency = "USD";
}