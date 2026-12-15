package evrent.auth;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-3: rotating refresh tokens, reuse detection, logout, and revocation on password change and ban. */
class RefreshTokenFlowTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired ProfileRepository profileRepository;
    @Autowired JdbcTemplate jdbc;

    private String loginJson(Profile p) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + p.getEmail() + "\",\"password\":\"TestPass@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").isString())
                .andExpect(jsonPath("$.data.expiresIn").value(1800))
                .andReturn().getResponse().getContentAsString();
    }

    private String refresh(String token, int expectedStatus) throws Exception {
        return mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + token + "\"}"))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
    }

    private static String read(String json, String path) {
        return JsonPath.read(json, path);
    }

    @Test
    void refreshRotatesAndReuseRevokesTheFamily() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String first = read(loginJson(user), "$.data.refreshToken");

        String r1 = refresh(first, 200);
        String second = read(r1, "$.data.refreshToken");
        assertNotEquals(first, second);
        mockMvc.perform(get("/profiles/me").header("Authorization", "Bearer " + read(r1, "$.data.token")))
                .andExpect(status().isOk());

        // pretend the first token was rotated a minute ago, then an attacker replays it
        jdbc.update("update refresh_tokens set rotated_at = now() - interval '1 minute' where rotated_at is not null and profile_id = ?",
                user.getId());
        refresh(first, 401);
        // the legitimate holder's newer token died with the family
        refresh(second, 401);
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String token = read(loginJson(user), "$.data.refreshToken");
        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + token + "\"}")).andExpect(status().isOk());
        refresh(token, 401);
    }

    @Test
    void passwordChangeRevokesOtherSessionsButKeepsTheCaller() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String otherSession = loginJson(user);
        String oldAccess = auth.bearerToken(profileRepository.findById(user.getId()).orElseThrow());

        String changed = mockMvc.perform(post("/auth/change-password").header("Authorization", oldAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"TestPass@123\",\"newPassword\":\"An0ther-Strong-Pass\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/profiles/me").header("Authorization", oldAccess)).andExpect(status().is4xxClientError());
        refresh(read(otherSession, "$.data.refreshToken"), 401);
        mockMvc.perform(get("/profiles/me").header("Authorization", "Bearer " + read(changed, "$.data.token")))
                .andExpect(status().isOk());
    }

    @Test
    void banRevokesSessions() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String session = loginJson(user);
        Profile admin = auth.createAdmin();
        mockMvc.perform(post("/admin/users/{id}/ban", user.getId()).header("Authorization", auth.bearerToken(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                .andExpect(status().isOk());
        refresh(read(session, "$.data.refreshToken"), 401);
    }
}
