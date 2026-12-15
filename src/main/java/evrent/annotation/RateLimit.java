package evrent.annotation;

import evrent.enums.RateLimitType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Sliding-window rate limit on a controller method. Repeat it to limit on several dimensions at once
 * (for example per IP and per account on login).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(RateLimits.class)
public @interface RateLimit {

    /** Business prefix of the counter, e.g. "login". */
    String key() default "default";

    /** Maximum requests inside the window. */
    int limit() default 5;

    /** Window length in seconds. */
    int periodSeconds() default 60;

    /** What the counter is keyed by. */
    RateLimitType type() default RateLimitType.IP;

    /**
     * What to do when Redis is unavailable (decision D4): true rejects the request (used for /auth/*),
     * false lets it through and logs.
     */
    boolean failClosed() default false;
}
