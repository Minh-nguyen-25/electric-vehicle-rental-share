package evrent.service;

import evrent.dto.*;

public interface AuthService {
    AuthResponse registerWithPhone(RegisterWithPhoneRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse verifyEmail(VerifyEmailRequest request);
    void forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);
    void changePassword(ChangePasswordRequest request);
    AuthResponse loginWithOAuth(OAuthLoginRequest request);
    AuthResponse submitOAuthEmail(SubmitOAuthEmailRequest request);
    AuthResponse confirmOAuthLink(ConfirmOAuthLinkRequest request);
    void resendOAuthLinkOtp(String email);
    void resendOtp(ResendOtpRequest request);
}
