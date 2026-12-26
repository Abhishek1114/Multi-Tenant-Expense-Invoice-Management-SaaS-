package com.yourapp.expenseinvoice.ratelimit;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class RateLimitedException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitedException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts, retry later");
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
