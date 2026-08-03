package com.alekhya.auth.twofactor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TwoFactorLoginRequest(
        @NotBlank String pendingTwoFactorToken,
        @NotBlank @Pattern(regexp = "\\d{6}") String code) {
}
