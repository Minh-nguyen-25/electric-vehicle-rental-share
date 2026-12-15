package evrent.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Business counters next to the built-in HTTP/JVM/DB metrics (see /actuator/metrics, admin only). */
@Component
@RequiredArgsConstructor
public class AppMetrics {

    private final MeterRegistry registry;

    /** PayOS webhook, by outcome: settled, ignored, rejected_signature, rejected_payload, error. */
    public void webhook(String outcome) {
        Counter.builder("evrent.webhook.payos").tag("outcome", outcome).register(registry).increment();
    }

    /** Requests refused by a rate limit: by limit type, and whether Redis was down (fail-closed). */
    public void rateLimited(String type, boolean redisUnavailable) {
        Counter.builder("evrent.ratelimit.rejected").tag("type", type)
                .tag("reason", redisUnavailable ? "redis_unavailable" : "limit").register(registry).increment();
    }

    /** Write conflicts answered with 409: optimistic_lock or data_integrity. */
    public void conflict(String kind) {
        Counter.builder("evrent.conflict").tag("kind", kind).register(registry).increment();
    }
}
