package evrent.security;

import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-3/P4-6: anonymous calls to protected APIs are 401, and security headers are always present. */
class SecurityHeadersTest extends AbstractIntegrationTest {

    @Test
    void anonymousIs401WithSecurityHeaders() throws Exception {
        mockMvc.perform(get("/profiles/me").secure(true))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Strict-Transport-Security"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"));
    }

    @Test
    void expiredOrForeignTokenIs401() throws Exception {
        mockMvc.perform(get("/profiles/me").header("Authorization", "Bearer eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4In0."))
                .andExpect(status().isUnauthorized());
    }
}
