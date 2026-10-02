package evrent.service;

import evrent.dto.*;

public interface AuthService {
    AuthResponse registerWithPhone(RegisterWithPhoneRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse verifyEmail(VerifyEmailRequest request);
    void forgotPassword(ForgotPasswordRequest request);
    void changePassword(ChangePasswordRequest request);
    AuthResponse loginWithOAuth(OAuthLoginRequest request);
    void resendOtp(ResendOtpRequest request);
    void debugCleanup();
}
