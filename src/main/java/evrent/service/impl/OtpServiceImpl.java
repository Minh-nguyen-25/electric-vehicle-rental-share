package evrent.service.impl;

import tools.jackson.databind.ObjectMapper;
import evrent.dto.PendingRegistration;
import evrent.exception.BadRequestException;
import evrent.service.OtpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpServiceImpl implements OtpService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final String PENDING_PREFIX  = "register:pending:";
    private static final String COOLDOWN_PREFIX = "OTP:COOLDOWN:";
    private static final String ATTEMPTS_PREFIX = "OTP:ATTEMPTS:";

    private static final long PENDING_TTL_SECONDS  = 300; // 5 phút
    private static final long COOLDOWN_TTL_SECONDS = 60;
    private static final int  MAX_ATTEMPTS         = 5;

    @Override
    public String generateAndSaveOtp(String email) {
        String code = generateSixDigitCode();

        // Cập nhật otpCode bên trong pending key
        String raw = redisTemplate.opsForValue().get(PENDING_PREFIX + email);
        if (raw != null) {
            try {
                PendingRegistration pending = objectMapper.readValue(raw, PendingRegistration.class);
                pending.setOtpCode(code);
                Long remainingTtl = redisTemplate.getExpire(PENDING_PREFIX + email, TimeUnit.SECONDS);
                long ttl = (remainingTtl != null && remainingTtl > 0) ? remainingTtl : PENDING_TTL_SECONDS;
                redisTemplate.opsForValue().set(PENDING_PREFIX + email, objectMapper.writeValueAsString(pending), ttl, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.error("[OTP] Failed to update OTP in pending key for {}", email, e);
            }
        }

        // Reset attempts, đặt cooldown
        redisTemplate.delete(ATTEMPTS_PREFIX + email);
        redisTemplate.opsForValue().set(COOLDOWN_PREFIX + email, "1", COOLDOWN_TTL_SECONDS, TimeUnit.SECONDS);

        return code;
    }

    @Override
    public boolean verifyOtp(String email, String inputCode) {
        String attemptsKey = ATTEMPTS_PREFIX + email;

        // 1. Kiểm tra số lần nhập sai
        String attemptsStr = redisTemplate.opsForValue().get(attemptsKey);
        int attempts = attemptsStr != null ? Integer.parseInt(attemptsStr) : 0;
        if (attempts >= MAX_ATTEMPTS) {
            redisTemplate.delete(PENDING_PREFIX + email);
            redisTemplate.delete(attemptsKey);
            throw new BadRequestException("Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần. Phiên đăng ký đã bị hủy, vui lòng đăng ký lại.");
        }

        // 2. Đọc OTP từ pending key
        String raw = redisTemplate.opsForValue().get(PENDING_PREFIX + email);
        if (raw == null) {
            throw new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại.");
        }

        String savedCode;
        try {
            PendingRegistration pending = objectMapper.readValue(raw, PendingRegistration.class);
            savedCode = pending.getOtpCode();
        } catch (Exception e) {
            throw new BadRequestException("Lỗi đọc thông tin xác thực. Vui lòng thử lại.");
        }

        // 3. So sánh OTP
        if (!inputCode.equals(savedCode)) {
            redisTemplate.opsForValue().increment(attemptsKey);
            redisTemplate.expire(attemptsKey, PENDING_TTL_SECONDS, TimeUnit.SECONDS);
            int remaining = MAX_ATTEMPTS - (attempts + 1);
            throw new BadRequestException("Mã OTP không chính xác. Bạn còn " + remaining + " lần thử.");
        }

        return true;
    }

    @Override
    public String resendOtp(String email) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(COOLDOWN_PREFIX + email))) {
            Long expire = redisTemplate.getExpire(COOLDOWN_PREFIX + email, TimeUnit.SECONDS);
            throw new BadRequestException("Vui lòng đợi " + (expire != null ? expire : 60) + " giây để yêu cầu mã mới.");
        }
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(PENDING_PREFIX + email))) {
            throw new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại.");
        }
        return generateAndSaveOtp(email);
    }

    public String generateSixDigitCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }
}
