package evrent.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Aborts startup when required secrets are missing, too short, or still set to a known default.
 * Registered via META-INF/spring.factories so it runs before any bean is created.
 */
public class StartupSecretsValidator implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final int MIN_JWT_SECRET_BYTES = 32;
    private static final Set<String> KNOWN_DEFAULTS = Set.of(
            "change-me-in-production",
            "change-this-secret-to-a-long-random-value-before-production");

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        validate(event.getEnvironment());
    }

    public static void validate(Environment env) {
        String jwt = env.getProperty("app.jwt.secret");
        if (jwt == null || jwt.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is required (app.jwt.secret is missing)");
        }
        if (KNOWN_DEFAULTS.contains(jwt.trim())) {
            throw new IllegalStateException("JWT_SECRET must not be a known default value");
        }
        if (jwt.getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least " + MIN_JWT_SECRET_BYTES + " bytes");
        }
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            requireNonBlank(env, "app.bank-transfer.webhook-secret", "BANK_TRANSFER_WEBHOOK_SECRET");
            requireNonBlank(env, "payos.checksum-key", "PAYOS_CHECKSUM_KEY");
        }
    }

    private static void requireNonBlank(Environment env, String property, String envName) {
        String v = env.getProperty(property);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException(envName + " is required in the prod profile");
        }
    }
}
