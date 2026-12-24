package com.yourapp.expenseinvoice.ratelimit;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    @Test
    void allowsRequestsWhenRedisIsDown() {
        RateLimiter limiter = new RateLimiter(new RateLimitProperties(true, "redis://localhost:1", Map.of()));

        assertThat(limiter.tryConsume(UUID.randomUUID(), "FREE")).isEmpty();
        assertThat(limiter.tryConsume(UUID.randomUUID(), "FREE")).isEmpty();

        limiter.close();
    }
}
