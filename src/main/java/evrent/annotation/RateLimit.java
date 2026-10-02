package evrent.annotation;

import evrent.enums.RateLimitType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /**
     * Tiền tố định danh nghiệp vụ (ví dụ: "register", "forgot-password", "login")
     */
    String key() default "default";

    /**
     * Số lượng request tối đa cho phép trong một chu kỳ
     */
    int limit() default 5;

    /**
     * Chu kỳ tính giới hạn theo giây (mặc định 60s)
     */
    int periodSeconds() default 60;

    /**
     * Định danh theo chiều nào (IP, Email, ...)
     */
    RateLimitType type() default RateLimitType.IP;
}
