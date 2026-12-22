package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "tenant_sequence")
@Getter
@NoArgsConstructor
public class TenantSequence extends TenantAwareEntity {

    @Column(name = "sequence_name", nullable = false, updatable = false, length = 64)
    private String sequenceName;

    @Column(name = "next_value", nullable = false)
    private long nextValue;

    /** Returns the current value and advances the counter. Caller must hold the row lock. */
    long takeNext() {
        return nextValue++;
    }
}
