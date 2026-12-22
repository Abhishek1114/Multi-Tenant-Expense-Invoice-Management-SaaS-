package com.yourapp.expenseinvoice.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterTenantRequest(
    @NotBlank String companyName,
    @NotBlank @Pattern(regexp = "^[a-z0-9-]{3,63}$", message = "lowercase letters, digits and hyphens only, 3-63 chars")
    String subdomain,
    @NotBlank @Email String adminEmail,
    @NotBlank @Size(min = 8, max = 100) String adminPassword,
    String planName
) {}