package evrent.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartupSecretsValidatorTest {

    private static final String GOOD = "0123456789abcdef0123456789abcdef";

    @Test
    void rejectsMissingJwtSecret() {
        assertThatThrownBy(() -> StartupSecretsValidator.validate(new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void rejectsShortJwtSecret() {
        MockEnvironment env = new MockEnvironment().withProperty("app.jwt.secret", "a".repeat(31));
        assertThatThrownBy(() -> StartupSecretsValidator.validate(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void rejectsKnownDefaultSecrets() {
        for (String s : new String[]{"change-me-in-production",
                "change-this-secret-to-a-long-random-value-before-production"}) {
            MockEnvironment env = new MockEnvironment().withProperty("app.jwt.secret", s);
            assertThatThrownBy(() -> StartupSecretsValidator.validate(env))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_SECRET");
        }
    }

    @Test
    void requiresWebhookSecretsInProd() {
        MockEnvironment noBank = new MockEnvironment()
                .withProperty("app.jwt.secret", GOOD)
                .withProperty("payos.checksum-key", "k");
        noBank.setActiveProfiles("prod");
        assertThatThrownBy(() -> StartupSecretsValidator.validate(noBank))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BANK_TRANSFER_WEBHOOK_SECRET");

        MockEnvironment noPayos = new MockEnvironment()
                .withProperty("app.jwt.secret", GOOD)
                .withProperty("app.bank-transfer.webhook-secret", "s")
                .withProperty("payos.checksum-key", " ");
        noPayos.setActiveProfiles("prod");
        assertThatThrownBy(() -> StartupSecretsValidator.validate(noPayos))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PAYOS_CHECKSUM_KEY");
    }

    @Test
    void acceptsValidConfig() {
        MockEnvironment env = new MockEnvironment().withProperty("app.jwt.secret", GOOD);
        env.setActiveProfiles("dev");
        assertThatCode(() -> StartupSecretsValidator.validate(env)).doesNotThrowAnyException();
    }
}
