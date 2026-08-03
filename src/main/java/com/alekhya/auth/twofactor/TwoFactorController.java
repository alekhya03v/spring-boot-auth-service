package com.alekhya.auth.twofactor;

import com.alekhya.auth.auth.LoginResponse;
import com.alekhya.auth.auth.MessageResponse;
import com.alekhya.auth.token.TokenResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/auth/2fa")
public class TwoFactorController {

    private final TwoFactorService twoFactorService;

    public TwoFactorController(TwoFactorService twoFactorService) {
        this.twoFactorService = twoFactorService;
    }

    @PostMapping("/setup")
    public TwoFactorSetupResponse setup(Authentication authentication) {
        return twoFactorService.setup(UUID.fromString(authentication.getName()));
    }

    @PostMapping("/verify-setup")
    public MessageResponse verifySetup(Authentication authentication, @Valid @RequestBody TwoFactorCodeRequest request) {
        twoFactorService.verifySetup(UUID.fromString(authentication.getName()), request.code());
        return new MessageResponse("Two-factor authentication is enabled");
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody TwoFactorLoginRequest request) {
        TokenResponse tokens = twoFactorService.completeLogin(request);
        return new LoginResponse(tokens.accessToken(), tokens.refreshToken(), false, null);
    }
}
