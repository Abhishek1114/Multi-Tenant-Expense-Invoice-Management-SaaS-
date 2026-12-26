package com.yourapp.expenseinvoice.ratelimit;

import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * One token bucket per tenant in Redis. Fails OPEN: if Redis is unreachable the request is allowed.
 * Connects on first use, so the application also starts without Redis.
 */
@Slf4j
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimiter {

    public record Decision(boolean allowed, long limit, long remaining, long retryAfterSeconds) {}

    private static final long RETRY_AFTER_FAILURE_MS = 5_000;

    private final RateLimitProperties props;
    private volatile LettuceBasedProxyManager<String> buckets;
    private volatile long skipUntil;
    private RedisClient client;

    public RateLimiter(RateLimitProperties props) {
        this.props = props;
    }

    /** Empty means "not limited": switched off, or Redis is down. */
    public Optional<Decision> tryConsume(UUID tenantId, String plan) {
        if (!props.enabled() || System.currentTimeMillis() < skipUntil) {
            return Optional.empty();
        }
        return consume("rate:" + tenantId, props.limitFor(plan));
    }

    public boolean enabled() {
        return props.enabled();
    }

    /** Same bucket logic for any key; empty when switched off or Redis is down. */
    public Optional<Decision> consume(String key, int limit) {
        if (!props.enabled() || System.currentTimeMillis() < skipUntil) {
            return Optional.empty();
        }
        try {
            // The limit is part of the key, so a plan change starts a fresh bucket.
            ConsumptionProbe probe = buckets().builder()
                    .build(key + ":" + limit, () -> BucketConfiguration.builder()
                            .addLimit(l -> l.capacity(limit).refillGreedy(limit, Duration.ofMinutes(1)))
                            .build())
                    .tryConsumeAndReturnRemaining(1);
            long wait = (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L;
            return Optional.of(new Decision(probe.isConsumed(), limit, probe.getRemainingTokens(), wait));
        } catch (RuntimeException e) {
            skipUntil = System.currentTimeMillis() + RETRY_AFTER_FAILURE_MS;
            log.warn("Rate limiting skipped, Redis unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private LettuceBasedProxyManager<String> buckets() {
        LettuceBasedProxyManager<String> current = buckets;
        return current != null ? current : connect();
    }

    private synchronized LettuceBasedProxyManager<String> connect() {
        if (buckets != null) {
            return buckets;
        }
        if (client == null) {
            client = RedisClient.create();
            client.setOptions(ClientOptions.builder()
                    .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                    .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofMillis(500)).build())
                    .build());
        }
        RedisURI uri = RedisURI.create(props.redisUrl());
        uri.setTimeout(Duration.ofSeconds(1));
        StatefulRedisConnection<String, byte[]> connection =
                client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE), uri);
        buckets = Bucket4jLettuce.casBasedBuilder(connection)
                .expirationAfterWrite(ExpirationAfterWriteStrategy
                        .basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10)))
                .requestTimeout(Duration.ofMillis(500))
                .build();
        return buckets;
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.shutdown();
        }
    }
}
