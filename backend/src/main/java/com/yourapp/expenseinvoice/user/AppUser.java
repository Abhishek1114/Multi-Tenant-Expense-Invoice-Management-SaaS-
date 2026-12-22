package com.yourapp.expenseinvoice.user;

import java.util.UUID;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tenant-owned, but deliberately NOT extending TenantAwareEntity yet (see Phase
 * 0 notes: no entity may use @TenantId before Phase 2 wires
 * CurrentTenantIdentifierResolver). tenant_id is a plain, non-updatable column;
 * every repository query filters by it explicitly via CurrentUserProvider until
 * Phase 2 makes that automatic.
 */
@Getter
@Setter
@Entity
@Table(name = "app_user", uniqueConstraints = @UniqueConstraint(name = "uq_app_user_tenant_email", columnNames = {
		"tenant_id", "email" }))
@NoArgsConstructor
public class AppUser extends TenantAwareEntity {

	@Column(nullable = false, length = 255)
	private String email;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Role role;

	@Column(nullable = false)
	private boolean enabled = true;
}