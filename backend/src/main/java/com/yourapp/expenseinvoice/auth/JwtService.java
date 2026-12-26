package com.yourapp.expenseinvoice.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.springframework.stereotype.Component;

import com.yourapp.expenseinvoice.user.AppUser;

@Component
public class JwtService {

    private final SecretKey key;
    private final long accessTokenMinutes;
    private final long refreshTokenDays;

    public JwtService(JwtProperties props) {
        if (props.getSecret() == null || props.getSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set to at least 32 characters");
        }
        this.key = Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
        this.accessTokenMinutes = props.getAccessTokenMinutes();
        this.refreshTokenDays = props.getRefreshTokenDays();
    }

    public String generateAccessToken(AppUser user) {
        return buildToken(user, "access", Instant.now().plusSeconds(accessTokenMinutes * 60));
    }

    public String generateRefreshToken(AppUser user) {
        return buildToken(user, "refresh", Instant.now().plusSeconds(refreshTokenDays * 24 * 60 * 60));
    }

    public Instant refreshExpiry() {
        return Instant.now().plusSeconds(refreshTokenDays * 24 * 60 * 60);
    }

    public long accessTokenTtlSeconds() {
        return accessTokenMinutes * 60;
    }

    private String buildToken(AppUser user, String type, Instant expiry) {
        return Jwts.builder()
            .id(UUID.randomUUID().toString()) // two logins in the same second must differ
            .subject(user.getId().toString())
            .claim("tenantId", user.getTenantId().toString())
            .claim("role", user.getRole().name())
            .claim("email", user.getEmail())
            .claim("type", type)
            .issuedAt(Date.from(Instant.now()))
            .expiration(Date.from(expiry))
            .signWith(key)
            .compact();
    }

    /** @throws io.jsonwebtoken.JwtException if malformed, expired, or badly signed. */
    public Claims parseClaims(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public UUID getUserId(Claims claims) {
        return UUID.fromString(claims.getSubject());
    }

    public UUID getTenantId(Claims claims) {
        return UUID.fromString(claims.get("tenantId", String.class));
    }

    public String getRole(Claims claims) {
        return claims.get("role", String.class);
    }

    public boolean isRefreshToken(Claims claims) {
        return "refresh".equals(claims.get("type", String.class));
    }
}