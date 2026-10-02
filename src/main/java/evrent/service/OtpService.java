package evrent.service;

public interface OtpService {
    String generateAndSaveOtp(String email);
    boolean verifyOtp(String email, String code);
    String resendOtp(String email);
}
