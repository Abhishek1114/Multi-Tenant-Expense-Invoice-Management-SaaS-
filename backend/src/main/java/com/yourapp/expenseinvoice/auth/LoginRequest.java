package com.yourapp.expenseinvoice.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
    @NotBlank String subdomain,
    @NotBlank @Email String email,
    @NotBlank String password
) {}