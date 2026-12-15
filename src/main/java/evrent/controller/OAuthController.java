package evrent.controller;

import evrent.enums.RateLimitType;

import evrent.annotation.RateLimit;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import evrent.dto.ApiResponse;
import evrent.dto.AuthResponse;
import evrent.dto.ConfirmOAuthLinkRequest;
import evrent.dto.OAuthLoginRequest;
import evrent.dto.SubmitOAuthEmailRequest;
import evrent.service.OAuthLoginService;
import org.springframework.beans.factory.annotation.Value;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/auth/oauth")
@RequiredArgsConstructor
public class OAuthController {

    private final OAuthLoginService authService;

    @Value("${app.oauth.google.client-id:}")
    private String googleClientId;

    @Value("${app.oauth.facebook.app-id:}")
    private String facebookAppId;

    @Value("${app.oauth.redirect-uri:http://localhost:5173/auth/callback}")
    private String redirectUri;

    @RateLimit(key = "oauth-login", limit = 20, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> loginWithOAuth(@Valid @RequestBody OAuthLoginRequest request) {
        AuthResponse response = authService.loginWithOAuth(request);
        return ResponseEntity.ok(ApiResponse.success(response, "OAuth login succeeded"));
    }

    @RateLimit(key = "oauth-submit-email", limit = 5, periodSeconds = 600, type = RateLimitType.IP, failClosed = true)
    @PostMapping("/submit-email")
    public ResponseEntity<ApiResponse<AuthResponse>> submitOAuthEmail(@Valid @RequestBody SubmitOAuthEmailRequest request) {
        AuthResponse response = authService.submitOAuthEmail(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Đã gửi mã xác thực tới email."));
    }

    @RateLimit(key = "oauth-confirm-link", limit = 10, periodSeconds = 600, type = RateLimitType.IP, failClosed = true)
    @RateLimit(key = "oauth-confirm-link-account", limit = 6, periodSeconds = 600, type = RateLimitType.EMAIL, failClosed = true)
    @PostMapping("/confirm-link")
    public ResponseEntity<ApiResponse<AuthResponse>> confirmOAuthLink(@Valid @RequestBody ConfirmOAuthLinkRequest request) {
        AuthResponse response = authService.confirmOAuthLink(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Liên kết tài khoản thành công"));
    }

    @RateLimit(key = "oauth-resend-link-otp", limit = 5, periodSeconds = 600, type = RateLimitType.IP, failClosed = true)
    @PostMapping("/resend-link-otp")
    public ResponseEntity<ApiResponse<Void>> resendLinkOtp(@RequestParam String email) {
        authService.resendOAuthLinkOtp(email);
        return ResponseEntity.ok(ApiResponse.success(null, "Đã gửi lại mã OTP xác nhận liên kết."));
    }

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<Map<String, String>>> getOAuthConfig() {
        Map<String, String> config = new HashMap<>();
        config.put("googleClientId", googleClientId);
        config.put("facebookAppId", facebookAppId);
        config.put("redirectUri", redirectUri);
        return ResponseEntity.ok(ApiResponse.success(config));
    }
}
