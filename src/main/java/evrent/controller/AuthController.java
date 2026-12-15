package evrent.controller;

import evrent.dto.RefreshTokenRequest;

import evrent.annotation.RateLimit;
import evrent.dto.*;
import evrent.enums.RateLimitType;
import evrent.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register/phone")
    @RateLimit(key = "register", limit = 5, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    public ResponseEntity<ApiResponse<Object>> registerWithPhone(@Valid @RequestBody RegisterWithPhoneRequest request) {
        authService.registerWithPhone(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Mã xác thực đã được gửi đến email của bạn. Vui lòng kiểm tra hộp thư."));
    }

    @RateLimit(key = "login", limit = 10, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    @RateLimit(key = "login-account", limit = 10, periodSeconds = 900, type = RateLimitType.EMAIL, failClosed = true)
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Login succeeded"));
    }

    @RateLimit(key = "verify-email", limit = 10, periodSeconds = 600, type = RateLimitType.IP, failClosed = true)
    @RateLimit(key = "verify-email-account", limit = 6, periodSeconds = 600, type = RateLimitType.EMAIL, failClosed = true)
    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        AuthResponse response = authService.verifyEmail(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Email verified. Đăng nhập thành công!"));
    }

    @RateLimit(key = "resend-otp", limit = 5, periodSeconds = 600, type = RateLimitType.IP, failClosed = true)
    @RateLimit(key = "resend-otp-account", limit = 3, periodSeconds = 600, type = RateLimitType.EMAIL, failClosed = true)
    @PostMapping("/resend-otp")
    public ResponseEntity<ApiResponse<Object>> resendOtp(@Valid @RequestBody ResendOtpRequest request) {
        authService.resendOtp(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Nếu phiên đăng ký tồn tại, mã xác thực mới đã được gửi."));
    }

    @PostMapping("/forgot-password")
    @RateLimit(key = "forgot-password", limit = 3, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    public ResponseEntity<ApiResponse<Object>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi."));
    }

    @PostMapping("/reset-password")
    @RateLimit(key = "reset-password", limit = 5, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    public ResponseEntity<ApiResponse<Object>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Đặt lại mật khẩu thành công."));
    }

    @RateLimit(key = "change-password", limit = 5, periodSeconds = 600, type = RateLimitType.USER, failClosed = true)
    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<AuthResponse>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.changePassword(request),
                "Đổi mật khẩu thành công. Các phiên đăng nhập khác đã bị đăng xuất."));
    }

    @PostMapping("/refresh")
    @RateLimit(key = "refresh", limit = 60, periodSeconds = 60, type = RateLimitType.IP, failClosed = true)
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.refresh(request.refreshToken())));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Object>> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.ok(ApiResponse.success(null, "Đã đăng xuất."));
    }
}
