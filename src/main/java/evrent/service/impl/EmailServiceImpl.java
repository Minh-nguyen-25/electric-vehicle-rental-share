package evrent.service.impl;

import evrent.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailServiceImpl implements EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Override
    public void sendEmailVerificationCode(String to, String code) {
        String subject = "EV Rent - Ma xac thuc email";
        String body = "Ma xac thuc email cua ban la: " + code + ". Ma co hieu luc trong 5 phut.";
        send(to, subject, body);
    }

    @Override
    public void sendTemporaryPassword(String to, String temporaryPassword) {
        String subject = "EV Rent - Mat khau moi";
        String body = "Mat khau moi cua ban la: " + temporaryPassword + ". Hay dang nhap va doi mat khau som.";
        send(to, subject, body);
    }

    @Override
    public void sendPasswordResetToken(String to, String resetToken) {
        String subject = "EV Rent - Dat lai mat khau";
        String body = "Ma dat lai mat khau cua ban la: " + resetToken + ". Ma co hieu luc trong 15 phut va chi dung 1 lan.";
        send(to, subject, body);
    }

    @Override
    public void sendContactChangedNotice(String to, String changedField) {
        String subject = "EV Rent - Thong tin lien he da thay doi";
        String body = "Thong tin " + changedField + " cua tai khoan EV Rent vua duoc thay doi. "
                + "Neu khong phai ban thuc hien, hay dat lai mat khau va lien he ho tro ngay.";
        send(to, subject, body);
    }

    private void send(String to, String subject, String body) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("SMTP is not configured. Skipping email dispatch with subject '{}'", subject);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
