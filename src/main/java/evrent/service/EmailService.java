package evrent.service;

public interface EmailService {
    void sendEmailVerificationCode(String to, String code);
    void sendTemporaryPassword(String to, String temporaryPassword);
}
