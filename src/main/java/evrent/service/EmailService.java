package evrent.service;

public interface EmailService {
    void sendEmailVerificationCode(String to, String code);
    void sendTemporaryPassword(String to, String temporaryPassword);
    void sendPasswordResetToken(String to, String resetToken);

    /** Tells the previous address that the account's email or phone has just been changed. */
    void sendContactChangedNotice(String to, String changedField);
}
