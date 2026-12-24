package com.yourapp.expenseinvoice.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yourapp.expenseinvoice.auth.CurrentUser;
import com.yourapp.expenseinvoice.ratelimit.RateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

/**
 * Runs after TenantContextFilter: blocks suspended tenants and applies the per-tenant rate limit.
 * Status is read on every request, so suspension takes effect at once. NOT a @Component.
 */
public class TenantGuardFilter extends OncePerRequestFilter {

    private final TenantRepository tenants;
    private final RateLimiter limiter;
    private final ObjectMapper json;

    public TenantGuardFilter(TenantRepository tenants, RateLimiter limiter, ObjectMapper json) {
        this.tenants = tenants;
        this.limiter = limiter;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/auth/") || path.startsWith("/actuator") || path.startsWith("/platform/")
                || path.startsWith("/v3/api-docs") || path.startsWith("/swagger-ui");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            TenantGate gate = tenants.findGate(user.tenantId()).orElse(null);
            if (gate != null) {
                if (gate.status() == TenantStatus.SUSPENDED) {
                    reject(response, HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "This account is suspended");
                    return;
                }
                RateLimiter.Decision decision = limiter.tryConsume(user.tenantId(), gate.planName()).orElse(null);
                if (decision != null) {
                    response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
                    response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
                    if (!decision.allowed()) {
                        response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
                        reject(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                                "Too many requests, retry later");
                        return;
                    }
                }
            }
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, HttpStatus status, String code, String detail)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now().toString());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
