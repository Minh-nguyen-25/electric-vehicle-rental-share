package evrent.auth;

import evrent.entity.Profile;
import evrent.entity.UserProvider;
import evrent.repository.UserProviderRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthSecurityFixesTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @Autowired
    private UserProviderRepository userProviderRepository;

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
}
