package com.yourapp.expenseinvoice.tenant;

import com.yourapp.expenseinvoice.auth.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Copies tenantId from the authenticated principal (built from the JWT) into TenantContext.
 * Runs right AFTER JwtAuthenticationFilter. NOT a @Component (same reason as the JWT filter:
 * avoid Boot auto-registering it a second time as a global servlet filter).
 *
 * ASSUMPTION: CurrentUser exposes tenantId() and userId() returning UUID. Adjust if yours differs.
 */
public class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        TenantContext.clear(); // defensive: never inherit a stale value from a pooled thread
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof CurrentUser user) {
                TenantContext.set(user.tenantId());
                MDC.put("userId", String.valueOf(user.userId()));
            }
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            MDC.remove("userId");
        }
    }
}
