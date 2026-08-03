package com.alekhya.auth.auth;

public record LoginResponse(String accessToken, String refreshToken, boolean requiresTwoFactor, String pendingTwoFactorToken) {
}
