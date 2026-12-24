package com.yourapp.expenseinvoice.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Map;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(@DefaultValue("true") boolean enabled,
                                  @DefaultValue("redis://localhost:6379") String redisUrl,
                                  Map<String, Integer> perMinute) {

    private static final int FALLBACK = 60;

    public int limitFor(String plan) {
        return perMinute == null ? FALLBACK : perMinute.getOrDefault(plan, FALLBACK);
    }
}
