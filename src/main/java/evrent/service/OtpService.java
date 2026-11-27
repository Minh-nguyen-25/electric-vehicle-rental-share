package evrent.service;

public interface OtpService {
    String generateAndSaveOtp(String email);
    boolean verifyOtp(String email, String code);
    String resendOtp(String email);
    long consumeVerificationAttempt(String attemptsKey, String sessionKey, long ttlSeconds, int maxAttempts);
    boolean constantTimeEquals(String left, String right);
}
