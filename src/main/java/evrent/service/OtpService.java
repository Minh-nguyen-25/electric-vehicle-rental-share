package evrent.service;

public interface OtpService {
    String generateAndSaveOtp(String email);

    /** A uniformly random 6-digit code from a SecureRandom. */
    String generateSixDigitCode();
    boolean verifyOtp(String email, String code);
    String resendOtp(String email);
    long consumeVerificationAttempt(String attemptsKey, String sessionKey, long ttlSeconds, int maxAttempts);
    boolean constantTimeEquals(String left, String right);

    /** Keyed hash of an OTP bound to its email; this is what gets stored in Redis. */
    String hash(String email, String code);

    /** Constant-time check of a submitted code against a stored hash. */
    boolean matches(String email, String submittedCode, String storedHash);
}
