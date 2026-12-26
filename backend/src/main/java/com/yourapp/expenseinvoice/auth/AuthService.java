package com.yourapp.expenseinvoice.auth;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.util.Optional;

import com.yourapp.expenseinvoice.tenant.TenantSuspendedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import com.yourapp.expenseinvoice.billing.Plan;
import com.yourapp.expenseinvoice.billing.PlanRepository;
import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.InvalidCredentialsException;
import com.yourapp.expenseinvoice.tenant.Tenant;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.tenant.TenantRepository;
import com.yourapp.expenseinvoice.tenant.TenantStatus;
import com.yourapp.expenseinvoice.user.AppUser;
import com.yourapp.expenseinvoice.user.AppUserRepository;
import com.yourapp.expenseinvoice.user.Role;

/**
 * NOTE: no @Transactional on these methods. Hibernate fixes the tenant when a transaction
 * starts, so the tenant must be set (TenantContext.callAs) BEFORE the transaction begins.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AuthService {

    private final TenantRepository tenantRepository;
    private final PlanRepository planRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TransactionTemplate tx;
    private final RefreshTokenService refreshTokens;
    private final MeterRegistry metrics;

    public TokenResponse registerTenant(RegisterTenantRequest req) {
        if (tenantRepository.existsBySubdomain(req.subdomain())) {
            throw new ConflictException("Subdomain already taken: " + req.subdomain());
        }
        if (req.planName() != null && !"FREE".equals(req.planName())) {
            throw new BusinessRuleException("New accounts start on FREE; upgrade with PUT /billing/plan");
        }
        Plan plan = planRepository.findByName("FREE").orElseThrow();

        // tx 1: the tenant row (global entity, no tenant context needed)
        Tenant tenant = tx.execute(status -> {
            Tenant t = new Tenant();
            t.setName(req.companyName());
            t.setSubdomain(req.subdomain());
            t.setPlan(plan);
            t.setStatus(TenantStatus.ACTIVE);
            return tenantRepository.save(t);
        });

        // tx 2: the first admin, created INSIDE the new tenant's context
        AppUser admin;
        try {
            admin = TenantContext.callAs(tenant.getId(),
                () -> tx.execute(status -> appUserRepository.save(newAdmin(req))));
        } catch (RuntimeException e) {
            tenantRepository.deleteById(tenant.getId()); // compensate: no half-created tenant
            throw e;
        }
        return issueTokens(admin, UUID.randomUUID());
    }

    public TokenResponse login(LoginRequest req) {
        Tenant tenant = tenantRepository.findBySubdomain(req.subdomain())
            .orElseThrow(InvalidCredentialsException::new);
        AppUser user = TenantContext.callAs(tenant.getId(),
                () -> appUserRepository.findByEmail(req.email()))
            .orElseThrow(InvalidCredentialsException::new);
        if (!user.isEnabled() || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            metrics.counter("app.auth.failed_logins").increment();
            throw new InvalidCredentialsException();
        }
        // Checked after the password, so only a real user learns that the account is suspended.
        if (tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new TenantSuspendedException();
        }
        return issueTokens(user, UUID.randomUUID());
    }

    public TokenResponse refresh(RefreshRequest req) {
        Claims claims = refreshClaims(req.refreshToken()).orElseThrow(InvalidCredentialsException::new);
        UUID userId = jwtService.getUserId(claims);
        UUID tenantId = UUID.fromString(String.valueOf(claims.get("tenantId"))); // claim name per Phase 1 notes
        AppUser user = TenantContext.callAs(tenantId, () -> appUserRepository.findById(userId))
            .orElseThrow(InvalidCredentialsException::new);
        if (!user.isEnabled()) {
            throw new InvalidCredentialsException();
        }
        if (tenantRepository.findById(tenantId).orElseThrow(InvalidCredentialsException::new)
                .getStatus() != TenantStatus.ACTIVE) {
            throw new TenantSuspendedException();
        }
        UUID family = TenantContext.callAs(tenantId, () -> refreshTokens.familyOf(req.refreshToken()))
                .orElseThrow(InvalidCredentialsException::new);
        if (!TenantContext.callAs(tenantId, () -> refreshTokens.spend(req.refreshToken()))) {
            // A spent token came back: assume it was copied and end the whole login.
            log.warn("Refresh token reuse for user {}; revoking the token family", userId);
            TenantContext.runAs(tenantId, () -> refreshTokens.revokeFamily(family));
            throw new InvalidCredentialsException();
        }
        return issueTokens(user, family);
    }

    /** Always succeeds, so it reveals nothing about the token. */
    public void logout(RefreshRequest req) {
        refreshClaims(req.refreshToken()).ifPresent(claims ->
                TenantContext.runAs(jwtService.getTenantId(claims), () ->
                        refreshTokens.familyOf(req.refreshToken()).ifPresent(refreshTokens::revokeFamily)));
    }

    private Optional<Claims> refreshClaims(String token) {
        try {
            Claims claims = jwtService.parseClaims(token);
            return jwtService.isRefreshToken(claims) ? Optional.of(claims) : Optional.empty();
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private AppUser newAdmin(RegisterTenantRequest req) {
        AppUser admin = new AppUser();
        admin.setEmail(req.adminEmail());
        admin.setPasswordHash(passwordEncoder.encode(req.adminPassword()));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        return admin;
    }

    private TokenResponse issueTokens(AppUser user, UUID family) {
        String access = jwtService.generateAccessToken(user);
        String refresh = jwtService.generateRefreshToken(user);
        TenantContext.runAs(user.getTenantId(),
                () -> refreshTokens.save(user.getId(), family, refresh, jwtService.refreshExpiry()));
        return new TokenResponse(access, refresh, "Bearer", jwtService.accessTokenTtlSeconds());
    }
}