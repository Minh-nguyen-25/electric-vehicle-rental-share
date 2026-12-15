package evrent.service;

import evrent.dto.ContactChangeRequest;
import evrent.entity.Profile;
import evrent.exception.BadRequestException;
import evrent.repository.ProfileRepository;
import evrent.security.SecurityUtils;
import evrent.service.impl.OtpServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Email/phone changes need proof of ownership (P4-5): a code goes to the new email (or to the current
 * email when only the phone changes) and the change applies only after that code is confirmed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContactChangeService {

    private static final String PREFIX = "profile:contact-change:";
    private static final String ATTEMPTS_PREFIX = "profile:contact-change:attempts:";
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS = 5;

    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final OtpService otpService;
    private final EmailService emailService;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    record Pending(String email, String phone, String sentTo, String otpHash) {}

    public void start(ContactChangeRequest request) {
        Profile profile = currentProfile();
        String newEmail = normalizeEmail(request.email());
        String newPhone = blankToNull(request.phone());
        boolean emailChanges = newEmail != null && !newEmail.equalsIgnoreCase(Objects.toString(profile.getEmail(), ""));
        boolean phoneChanges = newPhone != null && !newPhone.equals(profile.getPhone());
        if (!emailChanges && !phoneChanges) {
            throw new BadRequestException("Không có thay đổi nào về email hoặc số điện thoại.");
        }
        if (emailChanges && profileRepository.existsByEmailAndIdNot(newEmail, profile.getId())) {
            throw new BadRequestException("Email này đã được đăng ký. Vui lòng sử dụng email khác.");
        }
        if (phoneChanges && profileRepository.existsByPhoneAndIdNot(newPhone, profile.getId())) {
            throw new BadRequestException("Số điện thoại này đã được đăng ký. Vui lòng sử dụng SĐT khác.");
        }
        String sendTo = emailChanges ? newEmail : profile.getEmail();
        if (sendTo == null || sendTo.isBlank()) {
            throw new BadRequestException("Tài khoản chưa có email để nhận mã xác nhận.");
        }

        String code = ((OtpServiceImpl) otpService).generateSixDigitCode();
        Pending pending = new Pending(emailChanges ? newEmail : null, phoneChanges ? newPhone : null, sendTo,
                otpService.hash(sendTo, code));
        redis.opsForValue().set(PREFIX + profile.getId(), objectMapper.writeValueAsString(pending), TTL);
        redis.delete(ATTEMPTS_PREFIX + profile.getId());
        emailService.sendEmailVerificationCode(sendTo, code);
    }

    @Transactional
    public Profile confirm(String code) {
        Profile profile = currentProfile();
        String key = PREFIX + profile.getId();
        String attemptsKey = ATTEMPTS_PREFIX + profile.getId();
        long attempt = otpService.consumeVerificationAttempt(attemptsKey, key, TTL.toSeconds(), MAX_ATTEMPTS);
        if (attempt == -2L) {
            throw new BadRequestException("Yêu cầu đổi thông tin đã hết hạn. Vui lòng gửi lại yêu cầu.");
        }
        if (attempt == -1L) {
            throw new BadRequestException("Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần. Vui lòng gửi lại yêu cầu.");
        }
        String raw = redis.opsForValue().get(key);
        if (raw == null) {
            throw new BadRequestException("Yêu cầu đổi thông tin đã hết hạn. Vui lòng gửi lại yêu cầu.");
        }
        Pending pending = objectMapper.readValue(raw, Pending.class);
        if (!otpService.matches(pending.sentTo(), code, pending.otpHash())) {
            throw new BadRequestException("Mã xác nhận không chính xác. Bạn còn " + (MAX_ATTEMPTS - attempt) + " lần thử.");
        }
        redis.delete(key);
        redis.delete(attemptsKey);

        String oldEmail = profile.getEmail();
        if (pending.email() != null) {
            if (profileRepository.existsByEmailAndIdNot(pending.email(), profile.getId())) {
                throw new BadRequestException("Email này đã được đăng ký. Vui lòng sử dụng email khác.");
            }
            profile.setEmail(pending.email());
            profile.setEmailVerified(true);
        }
        if (pending.phone() != null) {
            if (profileRepository.existsByPhoneAndIdNot(pending.phone(), profile.getId())) {
                throw new BadRequestException("Số điện thoại này đã được đăng ký. Vui lòng sử dụng SĐT khác.");
            }
            profile.setPhone(pending.phone());
        }
        Profile saved = profileRepository.save(profile);
        if (oldEmail != null && !oldEmail.isBlank()) {
            emailService.sendContactChangedNotice(oldEmail, pending.email() != null ? "email" : "so dien thoai");
        }
        return saved;
    }

    private Profile currentProfile() {
        UUID id = securityUtils.currentProfileId();
        return profileRepository.findById(id).orElseThrow(() -> new BadRequestException("Không tìm thấy tài khoản."));
    }

    private static String normalizeEmail(String email) {
        String e = blankToNull(email);
        return e == null ? null : e.toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
