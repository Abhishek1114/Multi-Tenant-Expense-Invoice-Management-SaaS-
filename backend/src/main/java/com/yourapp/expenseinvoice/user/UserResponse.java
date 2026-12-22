package com.yourapp.expenseinvoice.user;

import java.util.UUID;

public record UserResponse(UUID id, String email, Role role, boolean enabled) {}