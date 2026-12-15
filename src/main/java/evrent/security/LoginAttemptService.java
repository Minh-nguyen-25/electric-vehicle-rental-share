package evrent.security;

import evrent.exception.TooManyRequestsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Soft account lock: after {@value #MAX_FAILURES} wrong passwords within {@link #WINDOW} the account
 * refuses password logins until the window expires. A successful login clears the counter.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final String PREFIX = "auth:login-fail:";

    private static final DefaultRedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;

    /** Throws 429 if the account is currently locked. */
    public void ensureNotLocked(UUID profileId) {
        try {
            String raw = redis.opsForValue().get(PREFIX + profileId);
            if (raw != null && Long.parseLong(raw) >= MAX_FAILURES) {
                Long ttl = redis.getExpire(PREFIX + profileId);
                long wait = ttl != null && ttl > 0 ? ttl : WINDOW.toSeconds();
                throw new TooManyRequestsException(
                        "Tài khoản tạm khóa do nhập sai mật khẩu nhiều lần. Vui lòng thử lại sau "
                                + Math.max(1, wait / 60) + " phút hoặc đặt lại mật khẩu.", wait);
            }
        } catch (DataAccessException ex) {
            // The /auth rate limiter is fail-closed already; do not lock users out because of Redis.
            log.warn("[LoginAttempt] Redis unavailable: {}", ex.getMessage());
        }
    }

    public void recordFailure(UUID profileId) {
        try {
            Long n = redis.execute(INCR_WITH_TTL, List.of(PREFIX + profileId), String.valueOf(WINDOW.toSeconds()));
            if (n != null && n == MAX_FAILURES) {
                log.warn("[LoginAttempt] Account {} locked for {} after {} failures", profileId, WINDOW, n);
            }
        } catch (DataAccessException ex) {
            log.warn("[LoginAttempt] Redis unavailable: {}", ex.getMessage());
        }
    }

    public void reset(UUID profileId) {
        try {
            redis.delete(PREFIX + profileId);
        } catch (DataAccessException ex) {
            log.warn("[LoginAttempt] Redis unavailable: {}", ex.getMessage());
        }
    }
}
