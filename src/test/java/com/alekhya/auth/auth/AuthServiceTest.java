package com.alekhya.auth.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.alekhya.auth.common.ConflictException;
import com.alekhya.auth.common.UnauthorizedException;
import com.alekhya.auth.token.JwtService;
import com.alekhya.auth.token.RefreshTokenService;
import com.alekhya.auth.token.TokenResponse;
import com.alekhya.auth.user.User;
import com.alekhya.auth.user.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, passwordEncoder, redisTemplate, mailSender,
                refreshTokenService, jwtService, "http://localhost:8080");
    }

    @Test
    void signupRejectsAnEmailThatAlreadyExists() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(new User("Alice", "alice@example.com", "hash")));

        assertThatThrownBy(() -> authService.signup(new SignupRequest("Alice", "Alice@example.com", "password123")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        verifyNoInteractions(passwordEncoder, redisTemplate, mailSender);
    }

    @Test
    void loginRejectsAnUnverifiedAccount() {
        User user = new User("Alice", "alice@example.com", "hash");
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "password123")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("verification");
    }

    @Test
    void loginReturnsTokensForAVerifiedLocalAccount() {
        User user = verifiedUser();
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);
        when(refreshTokenService.createTokenPair(user)).thenReturn(new TokenResponse("access", "refresh"));

        LoginResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(response.accessToken()).isEqualTo("access");
        assertThat(response.refreshToken()).isEqualTo("refresh");
        assertThat(response.requiresTwoFactor()).isFalse();
        verify(refreshTokenService).createTokenPair(user);
    }

    @Test
    void loginReturnsAPendingTokenWhenTwoFactorAuthenticationIsEnabled() {
        User user = verifiedUser();
        user.setTwoFactorEnabled(true);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);
        when(jwtService.createPendingTwoFactorToken(user.getId())).thenReturn("pending-token");

        LoginResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(response.requiresTwoFactor()).isTrue();
        assertThat(response.pendingTwoFactorToken()).isEqualTo("pending-token");
        assertThat(response.accessToken()).isNull();
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void googleLoginReturnsTokensWhenTwoFactorAuthenticationIsDisabled() {
        User user = verifiedUser();
        OidcUser googleUser = googleUser();
        when(userRepository.findByGoogleSubject("google-subject")).thenReturn(Optional.of(user));
        when(refreshTokenService.createTokenPair(user)).thenReturn(new TokenResponse("access", "refresh"));

        LoginResponse response = authService.completeGoogleLogin(googleUser);

        assertThat(response.accessToken()).isEqualTo("access");
        assertThat(response.refreshToken()).isEqualTo("refresh");
        assertThat(response.requiresTwoFactor()).isFalse();
    }

    @Test
    void googleLoginReturnsAPendingTokenWhenTwoFactorAuthenticationIsEnabled() {
        User user = verifiedUser();
        user.setTwoFactorEnabled(true);
        OidcUser googleUser = googleUser();
        when(userRepository.findByGoogleSubject("google-subject")).thenReturn(Optional.of(user));
        when(jwtService.createPendingTwoFactorToken(user.getId())).thenReturn("pending-token");

        LoginResponse response = authService.completeGoogleLogin(googleUser);

        assertThat(response.requiresTwoFactor()).isTrue();
        assertThat(response.pendingTwoFactorToken()).isEqualTo("pending-token");
        assertThat(response.accessToken()).isNull();
        assertThat(response.refreshToken()).isNull();
        verifyNoInteractions(refreshTokenService);
    }

    private OidcUser googleUser() {
        OidcUser googleUser = mock(OidcUser.class);
        when(googleUser.getClaim("email_verified")).thenReturn(true);
        when(googleUser.getEmail()).thenReturn("alice@example.com");
        when(googleUser.getSubject()).thenReturn("google-subject");
        return googleUser;
    }

    private User verifiedUser() {
        User user = new User("Alice", "alice@example.com", "hash");
        user.setEmailVerified(true);
        return user;
    }
}
