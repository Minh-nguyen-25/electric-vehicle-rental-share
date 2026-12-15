package evrent.service.impl;

import evrent.dto.PendingRegistration;
import evrent.exception.BadRequestException;
import evrent.service.OtpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpServiceImpl implements OtpService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.otp.secret:${app.jwt.secret}}")
    private String otpSecret;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final String PENDING_PREFIX  = "register:pending:";
    private static final String COOLDOWN_PREFIX = "OTP:COOLDOWN:";
    private static final String ATTEMPTS_PREFIX = "OTP:ATTEMPTS:";

    private static final long PENDING_TTL_SECONDS  = 300; // 5 phút
    private static final long COOLDOWN_TTL_SECONDS = 60;
    private static final int  MAX_ATTEMPTS         = 5;

    private static final String CONSUME_ATTEMPT_LUA =
            "if redis.call('EXISTS', KEYS[2]) == 0 then " +
            "    return -2; " +
            "end; " +
            "local attempts = redis.call('INCR', KEYS[1]); " +
            "if attempts == 1 then " +
            "    redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])); " +
            "end; " +
            "if attempts > tonumber(ARGV[2]) then " +
            "    redis.call('DEL', KEYS[2]); " +
            "    redis.call('DEL', KEYS[1]); " +
            "    return -1; " +
            "end; " +
            "return attempts;";

    private final DefaultRedisScript<Long> consumeAttemptScript =
            new DefaultRedisScript<>(CONSUME_ATTEMPT_LUA, Long.class);

    @Override
    public String generateAndSaveOtp(String email) {
        String code = generateSixDigitCode();

        // Cập nhật otpCode bên trong pending key (không reset ATTEMPTS để chống bypass qua resend)
        String raw = redisTemplate.opsForValue().get(PENDING_PREFIX + email);
        if (raw != null) {
            try {
                PendingRegistration pending = objectMapper.readValue(raw, PendingRegistration.class);
                pending.setOtpHash(hash(email, code));
                Long remainingTtl = redisTemplate.getExpire(PENDING_PREFIX + email, TimeUnit.SECONDS);
                long ttl = (remainingTtl != null && remainingTtl > 0) ? remainingTtl : PENDING_TTL_SECONDS;
                redisTemplate.opsForValue().set(PENDING_PREFIX + email, objectMapper.writeValueAsString(pending), Duration.ofSeconds(ttl));
            } catch (Exception e) {
                log.error("[OTP] Failed to update OTP in pending key for {}", email, e);
            }
        }

        redisTemplate.opsForValue().set(COOLDOWN_PREFIX + email, "1", Duration.ofSeconds(COOLDOWN_TTL_SECONDS));

        return code;
    }

    @Override
    public boolean verifyOtp(String email, String inputCode) {
        String attemptsKey = ATTEMPTS_PREFIX + email;
        String pendingKey = PENDING_PREFIX + email;

        long attempt = consumeVerificationAttempt(attemptsKey, pendingKey, PENDING_TTL_SECONDS, MAX_ATTEMPTS);
        if (attempt == -2L) {
            throw new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại.");
        }
        if (attempt == -1L) {
            throw new BadRequestException("Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần. Phiên đăng ký đã bị hủy, vui lòng đăng ký lại.");
        }

        String raw = redisTemplate.opsForValue().get(pendingKey);
        if (raw == null) {
            throw new BadRequestException("Phiên đăng ký đã hết hạn. Vui lòng đăng ký lại.");
        }

        String savedCode;
        try {
            PendingRegistration pending = objectMapper.readValue(raw, PendingRegistration.class);
            savedCode = pending.getOtpHash();
        } catch (Exception e) {
            throw new BadRequestException("Lỗi đọc thông tin xác thực. Vui lòng thử lại.");
        }

        if (!matches(email, inputCode, savedCode)) {
            if (attempt >= MAX_ATTEMPTS) {
                redisTemplate.delete(pendingKey);
                redisTemplate.delete(attemptsKey);
                throw new BadRequestException("Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần. Phiên đăng ký đã bị hủy, vui lòng đăng ký lại.");
            }
            long remaining = MAX_ATTEMPTS - attempt;
            throw new BadRequestException("Mã OTP không chính xác. Bạn còn " + remaining + " lần thử.");
        }

        return true;
    }

    @Override
    public long consumeVerificationAttempt(String attemptsKey, String sessionKey, long ttlSeconds, int maxAttempts) {
        Long result = redisTemplate.execute(
                consumeAttemptScript,
                List.of(attemptsKey, sessionKey),
                String.valueOf(ttlSeconds),
                String.valueOf(maxAttempts)
        );
        return result != null ? result : -2L;
    }

    @Override
    public boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return MessageDigest.isEqual(
                left.getBytes(StandardCharsets.UTF_8),
                right.getBytes(StandardCharsets.UTF_8)
        );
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

    @Override
    public String hash(String email, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(otpSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String input = (email == null ? "" : email.trim().toLowerCase(Locale.ROOT)) + ":" + code;
            return HexFormat.of().formatHex(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot hash OTP", e);
        }
    }

    @Override
    public boolean matches(String email, String submittedCode, String storedHash) {
        if (submittedCode == null || storedHash == null) {
            return false;
        }
        return constantTimeEquals(hash(email, submittedCode.trim()), storedHash);
    }

    @Override
    public String generateSixDigitCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }
}
