package com.yourapp.expenseinvoice.ratelimit;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Limits for the unauthenticated /auth endpoints. Unlike the tenant limit this does NOT fail open:
 * without Redis it falls back to buckets held in this instance.
 */
@Component
public class AuthRateLimiter {

    private static final int MAX_LOCAL_BUCKETS = 10_000;

    private final RateLimiter redis;
    private final int perIp;
    private final int refreshPerIp;
    private final int perAccount;

    private final Map<String, Bucket> local = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
            return size() > MAX_LOCAL_BUCKETS;
        }
    };

    public AuthRateLimiter(RateLimiter redis,
                           @Value("${app.rate-limit.auth-per-ip:10}") int perIp,
                           @Value("${app.rate-limit.refresh-per-ip:30}") int refreshPerIp,
                           @Value("${app.rate-limit.auth-per-account:5}") int perAccount) {
        this.redis = redis;
        this.perIp = perIp;
        this.refreshPerIp = refreshPerIp;
        this.perAccount = perAccount;
    }

    public void checkIp(String ip) {
        check("auth:ip:" + ip, perIp);
    }

    public void checkRefresh(String ip) {
        check("auth:refresh:" + ip, refreshPerIp);
    }

    public void checkAccount(String subdomain, String email) {
        check("auth:account:" + (subdomain + "|" + email).toLowerCase(Locale.ROOT), perAccount);
    }

    private void check(String key, int limit) {
        if (!redis.enabled()) {
            return;
        }
        RateLimiter.Decision decision = redis.consume(key, limit).orElseGet(() -> consumeLocally(key, limit));
        if (!decision.allowed()) {
            throw new RateLimitedException(Math.max(1, decision.retryAfterSeconds()));
        }
    }

    private RateLimiter.Decision consumeLocally(String key, int limit) {
        Bucket bucket;
        synchronized (local) {
            bucket = local.computeIfAbsent(key, k -> Bucket.builder()
                    .addLimit(l -> l.capacity(limit).refillGreedy(limit, Duration.ofMinutes(1)))
                    .build());
        }
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        long wait = (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L;
        return new RateLimiter.Decision(probe.isConsumed(), limit, probe.getRemainingTokens(), wait);
    }
}
