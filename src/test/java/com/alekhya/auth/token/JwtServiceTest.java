package com.alekhya.auth.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.alekhya.auth.user.Role;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg5YWJjZGVmZ2hpamts";

    @Test
    void accessTokenContainsTheUserIdAndRole() {
        JwtService jwtService = new JwtService(SECRET);
        UUID userId = UUID.randomUUID();

        String token = jwtService.createAccessToken(userId, Role.ADMIN);

        assertThat(jwtService.getUserId(token)).isEqualTo(userId);
        assertThat(jwtService.parse(token).get("role", String.class)).isEqualTo("ADMIN");
    }

    @Test
    void pendingTwoFactorTokenHasTheExpectedPurpose() {
        JwtService jwtService = new JwtService(SECRET);

        String token = jwtService.createPendingTwoFactorToken(UUID.randomUUID());

        assertThat(jwtService.isPendingTwoFactorToken(token)).isTrue();
    }
}
