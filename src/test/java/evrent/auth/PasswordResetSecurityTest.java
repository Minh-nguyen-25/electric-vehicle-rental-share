package evrent.auth;

import evrent.entity.Profile;
import evrent.enums.Role;
import evrent.service.EmailService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PasswordResetSecurityTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private EmailService emailService;

    @Test
    void forgotPasswordMustNotEnumerateEmailsAndMustNotOverwriteExistingPassword() throws Exception {
        Profile victim = testAuthHelper.createUser(Role.USER, true, true, false);

        String existingReq = """
                { "email": "%s" }
                """.formatted(victim.getEmail());
        String missingReq = """
                { "email": "nonexistent-user-xyz@evrent.test" }
                """;

        MvcResult existingRes = mockMvc.perform(post("/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(existingReq))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult missingRes = mockMvc.perform(post("/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingReq))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode existingJson = objectMapper.readTree(existingRes.getResponse().getContentAsString());
        JsonNode missingJson = objectMapper.readTree(missingRes.getResponse().getContentAsString());
        assertEquals(existingJson.get("success"), missingJson.get("success"));
        assertEquals(existingJson.get("message"), missingJson.get("message"));
        assertEquals(existingJson.get("data"), missingJson.get("data"));

        // Victim's original password (TestPass@123) must still work until reset token is confirmed
        String loginPayload = """
                {
                  "username": "%s",
                  "password": "TestPass@123"
                }
                """.formatted(victim.getEmail());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk());

        // Capture the reset token sent to email and complete reset flow
        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendPasswordResetToken(eq(victim.getEmail()), tokenCaptor.capture());
        String resetToken = tokenCaptor.getValue();
        assertNotNull(resetToken);

        String resetPayload = """
                {
                  "token": "%s",
                  "newPassword": "NewSecurePass@999"
                }
                """.formatted(resetToken);

        mockMvc.perform(post("/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetPayload))
                .andExpect(status().isOk());

        // Single-use token: reusing it must fail
        mockMvc.perform(post("/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetPayload))
                .andExpect(status().isBadRequest());

        // New password works for login
        String newLoginPayload = """
                {
                  "username": "%s",
                  "password": "NewSecurePass@999"
                }
                """.formatted(victim.getEmail());
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newLoginPayload))
                .andExpect(status().isOk());
    }

    @Test
    void resendOtpMustNotEnumerateUnknownEmails() throws Exception {
        String missingResend = """
                { "email": "unknown-resend-xyz@evrent.test" }
                """;
        mockMvc.perform(post("/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingResend))
                .andExpect(status().isOk());
    }
}
