package evrent.service;

import evrent.dto.*;

public interface AuthService {
    AuthResponse registerWithPhone(RegisterWithPhoneRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse verifyEmail(VerifyEmailRequest request);
    void forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);
    AuthResponse changePassword(ChangePasswordRequest request);
    void resendOtp(ResendOtpRequest request);

    AuthResponse refresh(String refreshToken);

    void logout(String refreshToken);
}
