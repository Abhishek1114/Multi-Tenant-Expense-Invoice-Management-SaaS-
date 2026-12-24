package com.yourapp.expenseinvoice.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/billing")
@RequiredArgsConstructor
public class BillingController {

    public record ChangePlanRequest(@NotBlank String planName, String paymentToken) {}

    private final BillingService service;

    @GetMapping("/plan")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public BillingService.PlanView plan() {
        return service.currentPlan();
    }

    @GetMapping("/usage")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public BillingService.UsageView usage() {
        return service.usage();
    }

    @PutMapping("/plan")
    @PreAuthorize("hasRole('ADMIN')")
    public BillingService.UsageView changePlan(@Valid @RequestBody ChangePlanRequest request) {
        return service.changePlan(request.planName(), request.paymentToken());
    }
}
