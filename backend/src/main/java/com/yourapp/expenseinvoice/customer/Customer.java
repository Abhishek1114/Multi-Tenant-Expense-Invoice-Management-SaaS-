package com.yourapp.expenseinvoice.customer;

import org.hibernate.annotations.SQLRestriction;
import java.time.Instant;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@SQLRestriction("deleted_at is null")
@Table(name = "customer")
@Getter
@Setter
@NoArgsConstructor
public class Customer extends TenantAwareEntity {

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 254)
    private String email;

    @Column(name = "billing_address")
    private String billingAddress;

    @Column(name = "tax_id", length = 64)
    private String taxId;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
