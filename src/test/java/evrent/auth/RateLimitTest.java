package evrent.auth;

import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-1: login is limited per IP and per account; a forged X-Forwarded-For does not reset the counter. */
@TestPropertySource(properties = "app.rate-limit.enabled=true")
class RateLimitTest extends AbstractIntegrationTest {

    private MockHttpServletRequestBuilder login(String ip, String username) {
        return post("/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"wrong-password\"}");
    }

    @Test
    void eleventhLoginFromOneIpIs429EvenWithForgedForwardedFor() throws Exception {
        String ip = "10.9.0." + (int) (Math.random() * 200 + 1);
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(login(ip, "nobody-" + UUID.randomUUID() + "@evrent.test"))
                    .andExpect(status().is4xxClientError());
        }
        mockMvc.perform(login(ip, "nobody-" + UUID.randomUUID() + "@evrent.test")
                        .header("X-Forwarded-For", "203.0.113." + (int) (Math.random() * 200)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void oneAccountIsLimitedAcrossManyIps() throws Exception {
        String victim = "victim-" + UUID.randomUUID() + "@evrent.test";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(login("10.8." + i + ".1", victim)).andExpect(status().is4xxClientError());
        }
        mockMvc.perform(login("10.8.99.1", victim)).andExpect(status().isTooManyRequests());
    }
}
