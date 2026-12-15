package evrent.auth;

import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.service.OtpService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-5: own email/phone change only after confirming a code sent to the (new) email. */
class ContactChangeTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired ProfileRepository profileRepository;
    @Autowired OtpService otpService;

    /** Replace the emailed code with a known one, as if we had read the email. */
    private void knowCode(Profile p, String sentTo, String code) {
        String key = "profile:contact-change:" + p.getId();
        String json = stringRedisTemplate.opsForValue().get(key);
        String patched = json.replaceAll("\"otpHash\"\\s*:\\s*\"[0-9a-f]+\"", "\"otpHash\":\"" + otpService.hash(sentTo, code) + "\"");
        stringRedisTemplate.opsForValue().set(key, patched);
    }

    @Test
    void plainProfileUpdateCannotChangeEmailButOtpFlowCan() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String token = auth.bearerToken(user);
        String newEmail = "new-" + UUID.randomUUID().toString().substring(0, 8) + "@evrent.test";

        mockMvc.perform(put("/profiles/me").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + newEmail + "\"}"))
                .andExpect(status().isBadRequest());
        // sending the unchanged email with other edits is fine
        mockMvc.perform(put("/profiles/me").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"fullName\":\"Renamed\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/profiles/me/contact-change").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + newEmail + "\"}"))
                .andExpect(status().isOk());
        knowCode(user, newEmail, "123456");

        mockMvc.perform(post("/profiles/me/contact-change/confirm").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        assertEquals(user.getEmail(), profileRepository.findById(user.getId()).orElseThrow().getEmail());

        mockMvc.perform(post("/profiles/me/contact-change/confirm").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(newEmail));
    }

    @Test
    void phoneChangeIsConfirmedThroughCurrentEmailAndRejectsTakenNumbers() throws Exception {
        Profile user = auth.createVerifiedRenter();
        Profile other = auth.createVerifiedRenter();
        String token = auth.bearerToken(user);

        mockMvc.perform(post("/profiles/me/contact-change").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"" + other.getPhone() + "\"}"))
                .andExpect(status().isBadRequest());

        String newPhone = "0977" + (100000 + (int) (Math.random() * 899999));
        mockMvc.perform(post("/profiles/me/contact-change").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"" + newPhone + "\"}"))
                .andExpect(status().isOk());
        knowCode(user, user.getEmail(), "654321");
        mockMvc.perform(post("/profiles/me/contact-change/confirm").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"654321\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phone").value(newPhone));
    }
}
