package com.alekhya.auth.user;

import java.util.UUID;

public record UserResponse(UUID id, String name, String email, Role role, boolean emailVerified,
        AuthProvider provider, boolean twoFactorEnabled) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(),
                user.isEmailVerified(), user.getProvider(), user.isTwoFactorEnabled());
    }
}
