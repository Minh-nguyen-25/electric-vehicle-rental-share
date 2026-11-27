package evrent.auth;

import evrent.entity.Profile;
import evrent.entity.UserProvider;
import evrent.enums.Role;
import evrent.repository.ProfileRepository;
import evrent.repository.UserProviderRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthSecurityFixesTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @Autowired
    private UserProviderRepository userProviderRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Test
    void debugCleanupEndpointMustNotExistAndMustNotDeleteProviders() throws Exception {
        userProviderRepository.deleteAll();
        Profile user = testAuthHelper.createVerifiedRenter();
        userProviderRepository.save(UserProvider.builder()
                .profileId(user.getId())
                .provider("GOOGLE")
                .providerId("google-sub-123")
                .build());
        long beforeCount = userProviderRepository.count();
        assertEquals(1L, beforeCount);

        mockMvc.perform(get("/auth/oauth/debug-cleanup"))
                .andExpect(status().is4xxClientError());

        assertEquals(1L, userProviderRepository.count());
    }

    @Test
    void verifyEmailMustNotIssueJwtForAlreadyVerifiedAccountWithoutValidOtp() throws Exception {
        Profile admin = testAuthHelper.createUser(Role.ADMIN, true, true, false);
        String payload = """
                {
                  "email": "%s",
                  "code": "000000"
                }
                """.formatted(admin.getEmail());

        mockMvc.perform(post("/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void registerWithPhoneMustRejectAdminRoleMassAssignment() throws Exception {
        String payload = """
                {
                  "fullName": "Attacker",
                  "phone": "0999888777",
                  "email": "attacker-admin@evrent.test",
                  "password": "Password@123",
                  "role": "ADMIN"
                }
                """;

        mockMvc.perform(post("/auth/register/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void registerWithPhoneAllowsUserAndOwnerRoles() throws Exception {
        String userPayload = """
                {
                  "fullName": "Normal User",
                  "phone": "0911222333",
                  "email": "normal-user-reg@evrent.test",
                  "password": "Password@123",
                  "role": "USER"
                }
                """;
        mockMvc.perform(post("/auth/register/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userPayload))
                .andExpect(status().isOk());

        String ownerPayload = """
                {
                  "fullName": "Normal Owner",
                  "phone": "0911222444",
                  "email": "normal-owner-reg@evrent.test",
                  "password": "Password@123",
                  "role": "OWNER"
                }
                """;
        mockMvc.perform(post("/auth/register/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerPayload))
                .andExpect(status().isOk());
    }

    @Test
    void updateCurrentProfileMustNotAllowUserToEscalateRoleToOwnerOrAdmin() throws Exception {
        Profile renter = testAuthHelper.createUser(Role.USER, true, false, false);
        String token = testAuthHelper.bearerToken(renter);

        String payload = """
                {
                  "fullName": "Escalated User",
                  "role": "OWNER",
                  "isVerified": true
                }
                """;

        mockMvc.perform(put("/profiles/me")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().is4xxClientError());

        Profile reloaded = profileRepository.findById(renter.getId()).orElseThrow();
        assertEquals(Role.USER, reloaded.getRole());
        assertEquals(false, reloaded.getIsVerified());
    }
}
