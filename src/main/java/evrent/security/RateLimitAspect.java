package evrent.security;

import evrent.annotation.RateLimit;
import evrent.entity.Profile;
import evrent.enums.RateLimitType;
import evrent.exception.TooManyRequestsException;
import evrent.observability.AppMetrics;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Sliding-window limiter on Redis sorted sets. The client IP is the socket peer address: headers such as
 * X-Forwarded-For are only honoured when the server is configured to trust its proxy
 * (server.forward-headers-strategy), in which case the container rewrites the remote address itself.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    /**
     * KEYS[1] window zset. ARGV: now ms, window ms, limit, unique member.
     * Returns {allowed (1/0), retryAfterMs}.
     */
    private static final String SLIDING_WINDOW_LUA = """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            redis.call('ZREMRANGEBYSCORE', key, '-inf', now - window)
            local count = redis.call('ZCARD', key)
            if count >= limit then
              local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
              local retry = window
              if oldest[2] then retry = tonumber(oldest[2]) + window - now end
              return {0, retry}
            end
            redis.call('ZADD', key, now, ARGV[4])
            redis.call('PEXPIRE', key, window)
            return {1, 0}
            """;

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> SCRIPT = new DefaultRedisScript<>(SLIDING_WINDOW_LUA, List.class);

    private final StringRedisTemplate redisTemplate;
    private final AppMetrics metrics;

    /** Switch for test contexts that are not about rate limiting; always on in real deployments. */
    @Value("${app.rate-limit.enabled:true}")
    private boolean enabled = true;

    @Around("@annotation(evrent.annotation.RateLimit) || @annotation(evrent.annotation.RateLimits)")
    public Object enforceRateLimit(ProceedingJoinPoint joinPoint) throws Throwable {
        if (!enabled) {
            return joinPoint.proceed();
        }
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        Set<RateLimit> limits = AnnotatedElementUtils.findMergedRepeatableAnnotations(method, RateLimit.class);
        HttpServletRequest request = currentRequest();
        for (RateLimit limit : limits) {
            check(limit, resolveIdentifier(limit.type(), request, joinPoint.getArgs()));
        }
        return joinPoint.proceed();
    }

    @SuppressWarnings("unchecked")
    private void check(RateLimit limit, String identifier) {
        String key = "rate:sw:" + limit.key() + ":" + limit.type().name().toLowerCase(Locale.ROOT) + ":" + identifier;
        long now = System.currentTimeMillis();
        long windowMs = limit.periodSeconds() * 1000L;
        List<Long> result;
        try {
            result = redisTemplate.execute(SCRIPT, List.of(key), String.valueOf(now), String.valueOf(windowMs),
                    String.valueOf(limit.limit()), now + ":" + UUID.randomUUID());
        } catch (DataAccessException ex) {
            if (limit.failClosed()) {
                log.error("[RateLimit] Redis unavailable, rejecting {} (fail-closed)", limit.key());
                metrics.rateLimited(limit.key(), true);
                throw new TooManyRequestsException("Hệ thống đang bận. Vui lòng thử lại sau ít phút.", 30);
            }
            log.warn("[RateLimit] Redis unavailable, allowing {} (fail-open): {}", limit.key(), ex.getMessage());
            return;
        }
        if (result != null && result.size() >= 2 && result.get(0) == 0L) {
            long waitSeconds = Math.max(1, (result.get(1) + 999) / 1000);
            log.warn("[RateLimit] Blocked {} (limit {}/{}s), retry in {}s", key, limit.limit(), limit.periodSeconds(), waitSeconds);
            metrics.rateLimited(limit.key(), false);
            throw new TooManyRequestsException(
                    String.format("Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau %d giây.", waitSeconds), waitSeconds);
        }
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                ? attrs.getRequest() : null;
    }

    private String resolveIdentifier(RateLimitType type, HttpServletRequest request, Object[] args) {
        String ip = clientIp(request);
        return switch (type) {
            case IP_AND_ENDPOINT -> ip + ":" + (request != null ? request.getRequestURI() : "unknown");
            case EMAIL -> {
                String id = loginIdentifier(args);
                yield id != null ? "id:" + sha256(id.trim().toLowerCase(Locale.ROOT)) : ip;
            }
            case USER -> {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                yield auth != null && auth.getPrincipal() instanceof Profile p ? "user:" + p.getId() : ip;
            }
            case IP -> ip;
        };
    }

    /** The socket peer; with a trusted proxy configured, the container has already replaced it. */
    static String clientIp(HttpServletRequest request) {
        if (request == null || request.getRemoteAddr() == null) {
            return "unknown";
        }
        return request.getRemoteAddr();
    }

    private static String loginIdentifier(Object[] args) {
        if (args == null) {
            return null;
        }
        for (Object arg : args) {
            if (arg instanceof LoginIdentifier li) {
                return li.loginIdentifier();
            }
        }
        return null;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8))).substring(0, 32);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Implemented by request bodies that carry an account identifier (email or phone). */
    public interface LoginIdentifier {
        String loginIdentifier();
    }
}
