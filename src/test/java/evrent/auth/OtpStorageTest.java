package evrent.auth;

import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-4: Redis only holds a keyed hash of the OTP; weak passwords are refused at registration. */
class OtpStorageTest extends AbstractIntegrationTest {

    @Test
    void pendingRegistrationStoresOnlyTheOtpHash() throws Exception {
        String email = "otp-hash-" + UUID.randomUUID().toString().substring(0, 8) + "@evrent.test";
        mockMvc.perform(post("/auth/register/phone").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Otp User","phone":"0987%06d","email":"%s","password":"Long enough pass"}"""
                                .formatted((int) (Math.random() * 1_000_000), email)))
                .andExpect(status().isOk());

        String stored = stringRedisTemplate.opsForValue().get("register:pending:" + email);
        assertNotNull(stored);
        assertFalse(stored.contains("otpCode"), stored);
        assertTrue(stored.matches("(?s).*\"otpHash\"\\s*:\\s*\"[0-9a-f]{64}\".*"), stored);
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/auth/register/phone").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Weak","phone":"0911222333","email":"weak-%s@evrent.test","password":"12345678"}"""
                                .formatted(UUID.randomUUID().toString().substring(0, 6))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.password").exists());
    }
}
