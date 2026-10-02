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
        String body = "Ma xac thuc email cua ban la: " + code + ". Ma co hieu luc trong 10 phut.";
        send(to, subject, body);
    }

    @Override
    public void sendTemporaryPassword(String to, String temporaryPassword) {
        String subject = "EV Rent - Mat khau moi";
        String body = "Mat khau moi cua ban la: " + temporaryPassword + ". Hay dang nhap va doi mat khau som.";
        send(to, subject, body);
    }

    private void send(String to, String subject, String body) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("SMTP is not configured. Email to {} with subject '{}': {}", to, subject, body);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
