package com.yourapp.expenseinvoice.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByTenantIdAndEmail(UUID tenantId, String email);
    boolean existsByTenantIdAndEmail(UUID tenantId, String email);
    List<AppUser> findAllByTenantId(UUID tenantId);
    Optional<AppUser> findByIdAndTenantId(UUID id, UUID tenantId);
    Optional<AppUser> findByEmail(String email);
    boolean existsByEmail(String email);
    long countByRoleAndEnabledTrue(Role role);
}