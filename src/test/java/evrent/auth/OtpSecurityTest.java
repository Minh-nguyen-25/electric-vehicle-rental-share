package evrent.auth;

import evrent.dto.PendingOAuthLink;
import evrent.dto.PendingRegistration;
import evrent.enums.Role;
import evrent.support.AbstractIntegrationTest;
import evrent.support.ConcurrentTestRunner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OtpSecurityTest extends AbstractIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private evrent.service.OtpService otpService;

    @Test
    void concurrentWrongOtpAttemptsMustBeAtomicallyCappedAtFiveAndDeletePendingSession() throws Exception {
        String email = "race-otp-" + UUID.randomUUID().toString().substring(0, 6) + "@evrent.test";
        PendingRegistration pending = new PendingRegistration(
                "Race User",
                "0912345678",
                email,
                passwordEncoder.encode("Password@123"),
                Role.USER,
                otpService.hash(email, "654321")
        );
        stringRedisTemplate.opsForValue().set("register:pending:" + email, objectMapper.writeValueAsString(pending), 300, TimeUnit.SECONDS);

        String wrongPayload = """
                {
                  "email": "%s",
                  "code": "111111"
                }
                """.formatted(email);

        List<ConcurrentTestRunner.TaskResult<String>> results = ConcurrentTestRunner.runConcurrently(15, () -> {
            MvcResult res = mockMvc.perform(post("/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(wrongPayload))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            return res.getResponse().getContentAsString();
        });

        long stillHasRemainingTries = results.stream()
                .filter(ConcurrentTestRunner.TaskResult::isSuccess)
                .map(ConcurrentTestRunner.TaskResult::value)
                .filter(body -> body.contains("lần thử"))
                .count();

        assertTrue(stillHasRemainingTries <= 5,
                "At most 5 attempts should see remaining tries, got: " + stillHasRemainingTries);
        assertNull(stringRedisTemplate.opsForValue().get("register:pending:" + email),
                "Pending registration must be deleted once 5 wrong attempts are exceeded");

        // Even sending the real OTP afterwards must fail
        String validPayload = """
                {
                  "email": "%s",
                  "code": "654321"
                }
                """.formatted(email);
        mockMvc.perform(post("/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void oauthLinkOtpMustEnforceMaxAttemptsAndResendCooldown() throws Exception {
        String email = "oauth-otp-" + UUID.randomUUID().toString().substring(0, 6) + "@evrent.test";
        PendingOAuthLink link = PendingOAuthLink.builder()
                .email(email)
                .provider("FACEBOOK")
                .providerId("fb-id-1")
                .fullName("OAuth User")
                .otpHash(otpService.hash(email, "999888"))
                .isNewProfile(true)
                .build();
        stringRedisTemplate.opsForValue().set("oauth:link:pending:" + email, objectMapper.writeValueAsString(link), 300, TimeUnit.SECONDS);

        // 1. Cooldown check on resend-link-otp: first call sets cooldown, immediate second call must be blocked
        mockMvc.perform(post("/auth/oauth/resend-link-otp").param("email", email))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/oauth/resend-link-otp").param("email", email))
                .andExpect(status().isBadRequest());

        // Refresh known OTP code for attempt limit test
        link.setOtpHash(otpService.hash(email, "777666"));
        stringRedisTemplate.opsForValue().set("oauth:link:pending:" + email, objectMapper.writeValueAsString(link), 300, TimeUnit.SECONDS);

        String wrongPayload = """
                {
                  "email": "%s",
                  "code": "000000"
                }
                """.formatted(email);

        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/auth/oauth/confirm-link")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(wrongPayload))
                    .andExpect(status().isBadRequest());
        }

        assertNull(stringRedisTemplate.opsForValue().get("oauth:link:pending:" + email),
                "OAuth link session must be invalidated after exceeding max OTP attempts");

        String validPayload = """
                {
                  "email": "%s",
                  "code": "777666"
                }
                """.formatted(email);
        mockMvc.perform(post("/auth/oauth/confirm-link")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validOtpCannotBeReusedAfterSuccessfulVerification() throws Exception {
        String email = "reuse-otp-" + UUID.randomUUID().toString().substring(0, 6) + "@evrent.test";
        String phone = "09" + Math.abs(email.hashCode() % 100_000_000);
        PendingRegistration pending = new PendingRegistration(
                "Reuse User",
                phone,
                email,
                passwordEncoder.encode("Password@123"),
                Role.USER,
                otpService.hash(email, "123456")
        );
        stringRedisTemplate.opsForValue().set("register:pending:" + email, objectMapper.writeValueAsString(pending), 300, TimeUnit.SECONDS);

        String payload = """
                {
                  "email": "%s",
                  "code": "123456"
                }
                """.formatted(email);

        mockMvc.perform(post("/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        // Reusing the same OTP must fail
        mockMvc.perform(post("/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());
    }
}
