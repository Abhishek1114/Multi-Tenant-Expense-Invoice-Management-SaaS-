package com.yourapp.expenseinvoice.ratelimit;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthRateLimiterTest {

    @Test
    void stillLimitsWhenRedisIsDown() {
        RateLimiter redis = new RateLimiter(new RateLimitProperties(true, "redis://localhost:1", Map.of()));
        AuthRateLimiter limiter = new AuthRateLimiter(redis, 10, 30, 5);

        for (int i = 0; i < 5; i++) {
            assertThatCode(() -> limiter.checkAccount("acme", "a@x.test")).doesNotThrowAnyException();
        }
        assertThatThrownBy(() -> limiter.checkAccount("ACME", "A@x.test")).isInstanceOf(RateLimitedException.class);
        assertThatCode(() -> limiter.checkAccount("other", "a@x.test")).doesNotThrowAnyException();
        redis.close();
    }
}
