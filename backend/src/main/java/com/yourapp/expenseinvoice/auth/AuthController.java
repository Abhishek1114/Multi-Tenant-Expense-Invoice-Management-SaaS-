package com.yourapp.expenseinvoice.auth;

import com.yourapp.expenseinvoice.ratelimit.AuthRateLimiter;
import jakarta.servlet.http.HttpServletRequest;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiter limits;
    private final ClientIp clientIp;

    @PostMapping("/register-tenant")
    public ResponseEntity<TokenResponse> registerTenant(@Valid @RequestBody RegisterTenantRequest req,
                                                        HttpServletRequest http) {
        limits.checkIp(clientIp.of(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerTenant(req));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        limits.checkIp(clientIp.of(http));
        limits.checkAccount(req.subdomain(), req.email());
        return authService.login(req);
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req, HttpServletRequest http) {
        limits.checkRefresh(clientIp.of(http));
        return authService.refresh(req);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest req, HttpServletRequest http) {
        limits.checkRefresh(clientIp.of(http));
        authService.logout(req);
        return ResponseEntity.noContent().build();
    }
}