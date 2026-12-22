package com.yourapp.expenseinvoice.team;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** "employee reports to manager" (one manager per employee). Kept outside app_user so Phase 1 code is untouched. */
@Entity
@Table(name = "reporting_line")
@Getter
@NoArgsConstructor
public class ReportingLine extends TenantAwareEntity {

    @Column(name = "employee_id", nullable = false, updatable = false)
    private UUID employeeId;

    @Column(name = "manager_id", nullable = false)
    private UUID managerId;

    public ReportingLine(UUID employeeId, UUID managerId) {
        this.employeeId = employeeId;
        this.managerId = managerId;
    }

    public void reassign(UUID managerId) {
        this.managerId = managerId;
    }
}
