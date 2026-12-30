package com.alekhya.auth.auth;

import com.alekhya.auth.common.BadRequestException;
import com.alekhya.auth.common.ConflictException;
import com.alekhya.auth.common.NotFoundException;
import com.alekhya.auth.common.UnauthorizedException;
import com.alekhya.auth.token.JwtService;
import com.alekhya.auth.token.RefreshTokenService;
import com.alekhya.auth.token.TokenResponse;
import com.alekhya.auth.user.AuthProvider;
import com.alekhya.auth.user.User;
import com.alekhya.auth.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redisTemplate;
    private final JavaMailSender mailSender;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final String baseUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
            StringRedisTemplate redisTemplate, JavaMailSender mailSender,
            RefreshTokenService refreshTokenService, JwtService jwtService,
            @Value("${app.base-url}") String baseUrl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.redisTemplate = redisTemplate;
        this.mailSender = mailSender;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public void signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("An account already exists for this email address");
        }

        User user = new User(request.name().trim(), email, passwordEncoder.encode(request.password()));
        userRepository.save(user);
        sendVerificationEmail(user);
    }

    @Transactional
    public void verifyEmail(String token) {
        String key = verificationKey(token);
        String userId = redisTemplate.opsForValue().get(key);
        if (userId == null) {
            throw new BadRequestException("Verification link is invalid or expired");
        }

        User user = userRepository.findById(UUID.fromString(userId))
                .orElseThrow(() -> new NotFoundException("User not found"));
        user.setEmailVerified(true);
        user.updateTimestamp();
        redisTemplate.delete(key);
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }
        if (!user.isEmailVerified()) {
            throw new UnauthorizedException("Email verification is required before login");
        }
        return completeFirstFactor(user);
    }

    public LoginResponse completeGoogleLogin(OidcUser oidcUser) {
        Boolean emailVerified = oidcUser.getClaim("email_verified");
        String email = oidcUser.getEmail();
        if (!Boolean.TRUE.equals(emailVerified) || email == null) {
            throw new UnauthorizedException("Google did not provide a verified email address");
        }

        String subject = oidcUser.getSubject();
        User user = userRepository.findByGoogleSubject(subject).orElseGet(() -> findOrCreateGoogleUser(oidcUser));
        return completeFirstFactor(user);
    }

    private LoginResponse completeFirstFactor(User user) {
        if (user.isTwoFactorEnabled()) {
            return new LoginResponse(null, null, true, jwtService.createPendingTwoFactorToken(user.getId()));
        }
        return tokenResponse(refreshTokenService.createTokenPair(user));
    }

    private User findOrCreateGoogleUser(OidcUser oidcUser) {
        String email = normalizeEmail(oidcUser.getEmail());
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            String name = oidcUser.getFullName() == null ? email : oidcUser.getFullName();
            user = new User(name, email, null);
            user.setProvider(AuthProvider.GOOGLE);
            user.setEmailVerified(true);
        }
        user.setGoogleSubject(oidcUser.getSubject());
        user.updateTimestamp();
        return userRepository.save(user);
    }

    private LoginResponse tokenResponse(TokenResponse tokens) {
        return new LoginResponse(tokens.accessToken(), tokens.refreshToken(), false, null);
    }

    private void sendVerificationEmail(User user) {
        String token = newVerificationToken();
        redisTemplate.opsForValue().set(verificationKey(token), user.getId().toString(), Duration.ofHours(24));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(user.getEmail());
        message.setSubject("Account email verification");
        message.setText("Verification link:\n" + baseUrl + "/api/auth/verify-email?token=" + token);
        mailSender.send(message);
    }

    private String newVerificationToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String verificationKey(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return "email-verification:" + Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash verification token", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
