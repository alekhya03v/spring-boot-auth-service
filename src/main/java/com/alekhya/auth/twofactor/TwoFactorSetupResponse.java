package com.alekhya.auth.twofactor;

public record TwoFactorSetupResponse(String secret, String qrCodeImage) {
}
