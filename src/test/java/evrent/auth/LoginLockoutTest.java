package evrent.auth;

import evrent.entity.Profile;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P4-2: five wrong passwords lock the account for 15 minutes, even for the right password. */
class LoginLockoutTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void fiveFailuresLockTheAccount() throws Exception {
        Profile user = auth.createVerifiedRenter();
        for (int i = 0; i < 5; i++) {
            login(user.getEmail(), "wrong-" + i).andExpect(status().isBadRequest());
        }
        login(user.getEmail(), "TestPass@123").andExpect(status().isTooManyRequests());
        // the phone number reaches the same account and the same lock
        login(user.getPhone(), "TestPass@123").andExpect(status().isTooManyRequests());
    }

    @Test
    void successResetsTheCounter() throws Exception {
        Profile user = auth.createVerifiedRenter();
        for (int i = 0; i < 4; i++) {
            login(user.getEmail(), "wrong-" + i).andExpect(status().isBadRequest());
        }
        login(user.getEmail(), "TestPass@123").andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            login(user.getEmail(), "wrong-" + i).andExpect(status().isBadRequest());
        }
        login(user.getEmail(), "TestPass@123").andExpect(status().isOk());
    }
}
