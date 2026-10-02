package evrent.service.impl;

import tools.jackson.databind.ObjectMapper;
import evrent.dto.PendingRegistration;
import evrent.exception.BadRequestException;
import evrent.service.PendingRegistrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class PendingRegistrationServiceImpl implements PendingRegistrationService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String PENDING_PREFIX   = "register:pending:";
    private static final String COOLDOWN_PREFIX  = "OTP:COOLDOWN:";
    private static final String ATTEMPTS_PREFIX  = "OTP:ATTEMPTS:";
    // TTL 300s = 5 phút
    private static final long PENDING_TTL_SECONDS = 300;

    @Override
    public void savePending(PendingRegistration pending) {
        String key = PENDING_PREFIX + pending.getEmail();

        // Chặn nếu email đang trong trạng thái chờ xác thực
        Long remainingTtl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        if (remainingTtl != null && remainingTtl > 0) {
            long minutes = remainingTtl / 60;
            long seconds = remainingTtl % 60;
            String waitMsg = minutes > 0
                    ? String.format("%d phút %d giây", minutes, seconds)
                    : String.format("%d giây", seconds);
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email này đang trong quá trình xác thực OTP. Vui lòng kiểm tra hòm thư hoặc đợi " + waitMsg + " để thử lại."
            );
        }

        try {
            String json = objectMapper.writeValueAsString(pending);
            redisTemplate.opsForValue().set(key, json, PENDING_TTL_SECONDS, TimeUnit.SECONDS);
            // Đặt cooldown chống spam gửi lại mail (60s)
            redisTemplate.opsForValue().set(COOLDOWN_PREFIX + pending.getEmail(), "1", 60, TimeUnit.SECONDS);
            log.info("[PendingReg] Saved pending registration for {}", pending.getEmail());
        } catch (Exception e) {
            log.error("[PendingReg] Failed to serialize pending registration", e);
            throw new RuntimeException("Lỗi lưu thông tin đăng ký tạm thời.", e);
        }
    }

    @Override
    public Optional<PendingRegistration> findPending(String email) {
        String raw = redisTemplate.opsForValue().get(PENDING_PREFIX + email);
        if (raw == null) return Optional.empty();
        try {
            return Optional.of(objectMapper.readValue(raw, PendingRegistration.class));
        } catch (Exception e) {
            log.error("[PendingReg] Failed to deserialize pending for {}", email, e);
            return Optional.empty();
        }
    }

    @Override
    public boolean isPending(String email) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PENDING_PREFIX + email));
    }

    @Override
    public void clearAll(String email) {
        redisTemplate.delete(PENDING_PREFIX + email);
        redisTemplate.delete(COOLDOWN_PREFIX + email);
        redisTemplate.delete(ATTEMPTS_PREFIX + email);
        log.info("[PendingReg] Cleared all Redis keys for {}", email);
    }

    @Override
    public long getRemainingTtl(String email) {
        Long ttl = redisTemplate.getExpire(PENDING_PREFIX + email, TimeUnit.SECONDS);
        return ttl != null && ttl > 0 ? ttl : 0;
    }
}
