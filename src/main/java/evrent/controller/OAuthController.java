package evrent.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import evrent.dto.ApiResponse;
import evrent.dto.AuthResponse;
import evrent.dto.ConfirmOAuthLinkRequest;
import evrent.dto.OAuthLoginRequest;
import evrent.dto.SubmitOAuthEmailRequest;
import evrent.service.AuthService;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/auth/oauth")
@RequiredArgsConstructor
public class OAuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> loginWithOAuth(@Valid @RequestBody OAuthLoginRequest request) {
        AuthResponse response = authService.loginWithOAuth(request);
        return ResponseEntity.ok(ApiResponse.success(response, "OAuth login succeeded"));
    }

    @PostMapping("/submit-email")
    public ResponseEntity<ApiResponse<AuthResponse>> submitOAuthEmail(@Valid @RequestBody SubmitOAuthEmailRequest request) {
        AuthResponse response = authService.submitOAuthEmail(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Đã gửi mã xác thực tới email."));
    }

    @PostMapping("/confirm-link")
    public ResponseEntity<ApiResponse<AuthResponse>> confirmOAuthLink(@Valid @RequestBody ConfirmOAuthLinkRequest request) {
        AuthResponse response = authService.confirmOAuthLink(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Liên kết tài khoản thành công"));
    }

    @PostMapping("/resend-link-otp")
    public ResponseEntity<ApiResponse<Void>> resendLinkOtp(@RequestParam String email) {
        authService.resendOAuthLinkOtp(email);
        return ResponseEntity.ok(ApiResponse.success(null, "Đã gửi lại mã OTP xác nhận liên kết."));
    }

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<Map<String, String>>> getOAuthConfig() {
        Map<String, String> config = new HashMap<>();
        config.put("googleClientId", "123456789012-samplegoogleclientid.apps.googleusercontent.com");
        config.put("facebookAppId", "987654321098765");
        config.put("redirectUri", "https://ais-dev-eqdnldug3hdyfjx6yrweqn-958254768736.asia-southeast1.run.app/auth/callback");
        return ResponseEntity.ok(ApiResponse.success(config));
    }

    @GetMapping("/debug-cleanup")
    public String cleanup() {
        authService.debugCleanup();
        return "Cleaned up fake profiles";
    }
}
