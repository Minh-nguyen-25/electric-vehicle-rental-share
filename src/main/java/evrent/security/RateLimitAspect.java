package evrent.security;

import evrent.annotation.RateLimit;
import evrent.enums.RateLimitType;
import evrent.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private final StringRedisTemplate redisTemplate;

    private static final String LUA_SCRIPT =
            "local current = redis.call('INCR', KEYS[1]); " +
            "if tonumber(current) == 1 then " +
            "    redis.call('EXPIRE', KEYS[1], ARGV[2]); " +
            "end; " +
            "local ttl = redis.call('TTL', KEYS[1]); " +
            "return {current, ttl};";

    private final DefaultRedisScript<List> redisScript =
            new DefaultRedisScript<>(LUA_SCRIPT, List.class);

    @Around("@annotation(evrent.annotation.RateLimit)")
    public Object enforceRateLimit(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        RateLimit rateLimit = method.getAnnotation(RateLimit.class);

        if (rateLimit == null) {
            return joinPoint.proceed();
        }

        HttpServletRequest request = getHttpServletRequest();
        String identifier = resolveIdentifier(rateLimit.type(), request, joinPoint.getArgs());

        String redisKey = String.format("rate:limit:%s:%s", rateLimit.key(), identifier);

        List<Long> result = redisTemplate.execute(
                redisScript,
                Collections.singletonList(redisKey),
                String.valueOf(rateLimit.limit()),
                String.valueOf(rateLimit.periodSeconds())
        );

        if (result != null && result.size() >= 2) {
            long currentCount = result.get(0);
            long ttlSeconds = result.get(1);

            if (currentCount > rateLimit.limit()) {
                long waitTime = ttlSeconds > 0 ? ttlSeconds : rateLimit.periodSeconds();
                log.warn("[RateLimit] Blocked request for {} - current: {}, limit: {}, wait: {}s",
                        redisKey, currentCount, rateLimit.limit(), waitTime);
                throw new TooManyRequestsException(
                        String.format("Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau %d giây.", waitTime),
                        waitTime
                );
            }
        }

        return joinPoint.proceed();
    }

    private HttpServletRequest getHttpServletRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes != null ? attributes.getRequest() : null;
    }

    private String resolveIdentifier(RateLimitType type, HttpServletRequest request, Object[] args) {
        String ip = extractClientIp(request);
        switch (type) {
            case IP_AND_ENDPOINT:
                String uri = request != null ? request.getRequestURI() : "unknown";
                return ip + ":" + uri;
            case EMAIL:
                String email = extractEmailFromArgs(args);
                return email != null ? email : ip;
            case IP:
            default:
                return ip;
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }

    private String extractEmailFromArgs(Object[] args) {
        if (args == null) return null;
        for (Object arg : args) {
            if (arg instanceof evrent.dto.RegisterWithPhoneRequest reg) {
                return reg.getEmail();
            } else if (arg instanceof evrent.dto.ForgotPasswordRequest fp) {
                return fp.getEmail();
            } else if (arg instanceof evrent.dto.ResendOtpRequest ro) {
                return ro.getEmail();
            }
        }
        return null;
    }
}
