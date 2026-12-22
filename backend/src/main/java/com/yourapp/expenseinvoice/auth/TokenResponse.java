package com.yourapp.expenseinvoice.auth;

public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresInSeconds) {}