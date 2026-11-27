package evrent.auth;

import evrent.config.CorsConfig;
import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CorsSecurityTest extends AbstractIntegrationTest {

    @Test
    void applicationPropertiesMustNotContainWildcardCorsOrigin() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("src/main/resources/application.properties"));
        String corsLine = lines.stream()
                .filter(l -> l.startsWith("app.cors.allowed-origins="))
                .findFirst()
                .orElse("");
        assertFalse(corsLine.contains("*"), "app.cors.allowed-origins must not contain wildcard '*'");
    }

    @Test
    void corsConfigMustRejectWildcardOriginWhenAllowCredentialsIsTrue() {
        CorsConfig corsConfig = new CorsConfig();
        ReflectionTestUtils.setField(corsConfig, "allowedOrigins", "http://localhost:3000,*");
        assertThrows(IllegalStateException.class, corsConfig::corsConfigurationSource);
    }

    @Test
    void preflightRejectsEvilOriginAndAllowsConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/vehicles")
                        .header("Origin", "https://evil.attacker.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        mockMvc.perform(options("/vehicles")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
