package com.alekhya.auth.twofactor;

import com.alekhya.auth.common.BadRequestException;
import com.alekhya.auth.common.NotFoundException;
import com.alekhya.auth.common.UnauthorizedException;
import com.alekhya.auth.token.JwtService;
import com.alekhya.auth.token.RefreshTokenService;
import com.alekhya.auth.token.TokenResponse;
import com.alekhya.auth.user.User;
import com.alekhya.auth.user.UserRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TwoFactorService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public TwoFactorService(UserRepository userRepository, JwtService jwtService, RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public TwoFactorSetupResponse setup(UUID userId) {
        User user = findUser(userId);
        String secret = new DefaultSecretGenerator().generate();
        user.setTotpSecret(secret);
        user.setTwoFactorEnabled(false);
        user.updateTimestamp();
        return new TwoFactorSetupResponse(secret, createQrCode(user.getEmail(), secret));
    }

    @Transactional
    public void verifySetup(UUID userId, String code) {
        User user = findUser(userId);
        if (user.getTotpSecret() == null || !isValidCode(user.getTotpSecret(), code)) {
            throw new BadRequestException("Invalid two-factor code");
        }
        user.setTwoFactorEnabled(true);
        user.updateTimestamp();
    }

    public TokenResponse completeLogin(TwoFactorLoginRequest request) {
        if (!jwtService.isPendingTwoFactorToken(request.pendingTwoFactorToken())) {
            throw new UnauthorizedException("Invalid two-factor login token");
        }
        User user = findUser(jwtService.getUserId(request.pendingTwoFactorToken()));
        if (!user.isTwoFactorEnabled() || !isValidCode(user.getTotpSecret(), request.code())) {
            throw new UnauthorizedException("Invalid two-factor code");
        }
        return refreshTokenService.createTokenPair(user);
    }

    private boolean isValidCode(String secret, String code) {
        DefaultCodeGenerator generator = new DefaultCodeGenerator(HashingAlgorithm.SHA1);
        DefaultCodeVerifier verifier = new DefaultCodeVerifier(generator, new SystemTimeProvider());
        return verifier.isValidCode(secret, code);
    }

    private String createQrCode(String email, String secret) {
        try {
            String label = URLEncoder.encode("Auth Service:" + email, StandardCharsets.UTF_8);
            String uri = "otpauth://totp/" + label + "?secret=" + secret + "&issuer=Auth%20Service&period=30&digits=6";
            BitMatrix matrix = new QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, 250, 250);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (Exception exception) {
            throw new IllegalStateException("Could not create QR code", exception);
        }
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
