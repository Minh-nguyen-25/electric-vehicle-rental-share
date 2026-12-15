package evrent.auth;

import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;
import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.repository.UserProviderRepository;
import evrent.service.EmailService;
import evrent.service.OAuthProviderService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P7: OAuth sign-in after the split from AuthServiceImpl. */
class OAuthLoginFlowTest extends AbstractIntegrationTest {

    @MockitoBean OAuthProviderService providerService;
    @MockitoBean EmailService emailService;
    @Autowired TestAuthHelper auth;
    @Autowired ProfileRepository profileRepository;
    @Autowired UserProviderRepository userProviderRepository;

    private String login(String provider) {
        return "{\"provider\":\"" + provider + "\",\"accessToken\":\"t\"}";
    }

    private void provider(String id, String email, boolean verified) {
        when(providerService.loadUserInfo(any(), any(OAuthLoginRequest.class))).thenReturn(
                OAuthUserInfo.builder().providerId(id).email(email).fullName("OAuth User").emailVerified(verified).build());
    }

    @Test
    void verifiedGoogleEmailOfNewUserSignsUpAndLinkedAccountLogsInDirectly() throws Exception {
        String id = "g-" + UUID.randomUUID();
        String email = "oauth-" + UUID.randomUUID() + "@example.com";
        provider(id, email, true);
        mockMvc.perform(post("/auth/oauth/login").contentType(MediaType.APPLICATION_JSON).content(login("google")))
                .andExpect(status().isOk());
        Profile created = profileRepository.findByEmail(email).orElseThrow();
        assertTrue(userProviderRepository.existsByProfileIdAndProvider(created.getId(), "GOOGLE"));

        mockMvc.perform(post("/auth/oauth/login").contentType(MediaType.APPLICATION_JSON).content(login("google")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.profile.id").value(created.getId().toString()));
    }

    @Test
    void facebookLoginForAnExistingEmailRequiresTheOtpSentToThatEmail() throws Exception {
        Profile existing = auth.createVerifiedRenter();
        provider("fb-" + UUID.randomUUID(), existing.getEmail(), false);
        mockMvc.perform(post("/auth/oauth/login").contentType(MediaType.APPLICATION_JSON).content(login("facebook")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requireLinkingVerification").value(true))
                .andExpect(jsonPath("$.data.token").isEmpty());

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmailVerificationCode(eq(existing.getEmail()), code.capture());

        mockMvc.perform(post("/auth/oauth/confirm-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + existing.getEmail() + "\",\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/auth/oauth/confirm-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + existing.getEmail() + "\",\"code\":\"" + code.getValue() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.id").value(existing.getId().toString()));
        assertTrue(userProviderRepository.existsByProfileIdAndProvider(existing.getId(), "FACEBOOK"));
    }

    @Test
    void adminAccountsAreNeverLinkedThroughOAuth() throws Exception {
        Profile admin = auth.createAdmin();
        provider("g-" + UUID.randomUUID(), admin.getEmail(), true);
        mockMvc.perform(post("/auth/oauth/login").contentType(MediaType.APPLICATION_JSON).content(login("google")))
                .andExpect(status().isBadRequest());
    }
}
