package com.yourapp.expenseinvoice.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Every method needs the tenant to be set BEFORE it is called (the transaction binds to it). */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository tokens;

    @Transactional
    public void save(UUID userId, UUID familyId, String token, Instant expiresAt) {
        tokens.save(new RefreshToken(userId, familyId, hash(token), expiresAt));
    }

    @Transactional(readOnly = true)
    public Optional<UUID> familyOf(String token) {
        return tokens.findByTokenHash(hash(token)).map(RefreshToken::getFamilyId);
    }

    /** False if the token was already used or revoked. */
    @Transactional
    public boolean spend(String token) {
        return tokens.revoke(hash(token), Instant.now()) == 1;
    }

    @Transactional
    public void revokeFamily(UUID familyId) {
        tokens.revokeFamily(familyId, Instant.now());
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        tokens.revokeUser(userId, Instant.now());
    }

    @Transactional
    public void purgeExpired() {
        tokens.deleteExpired(Instant.now());
    }

    static String hash(String token) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
