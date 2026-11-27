package evrent.auth;

import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;
import evrent.exception.BadRequestException;
import evrent.service.impl.OAuthProviderServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OAuthProviderServiceTest {

    private static final String GOOGLE_CLIENT_ID = "evrent-google-client.apps.googleusercontent.com";
    private static final String FB_APP_ID = "1234567890";
    private static final String FB_APP_SECRET = "fb-secret-test";

    private OAuthProviderServiceImpl createService(RestClient.Builder builder) {
        OAuthProviderServiceImpl service = new OAuthProviderServiceImpl(new ObjectMapper());
        ReflectionTestUtils.setField(service, "restClient", builder.build());
        ReflectionTestUtils.setField(service, "googleClientId", GOOGLE_CLIENT_ID);
        ReflectionTestUtils.setField(service, "facebookAppId", FB_APP_ID);
        ReflectionTestUtils.setField(service, "facebookAppSecret", FB_APP_SECRET);
        return service;
    }

    @Test
    void googleIdTokenFromForeignClientAudienceMustBeRejected() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderServiceImpl service = createService(builder);

        long futureExp = Instant.now().plusSeconds(3600).getEpochSecond();
        server.expect(requestTo("https://oauth2.googleapis.com/tokeninfo?id_token=foreign-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "google-user-1",
                          "email": "victim@evrent.test",
                          "email_verified": "true",
                          "aud": "evil-attacker-app.apps.googleusercontent.com",
                          "iss": "https://accounts.google.com",
                          "exp": %d
                        }
                        """.formatted(futureExp), MediaType.APPLICATION_JSON));

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("GOOGLE");
        req.setIdToken("foreign-token");

        assertThrows(BadRequestException.class, () -> service.loadUserInfo("GOOGLE", req));
    }

    @Test
    void googleAccessTokenFromForeignClientAudienceMustBeRejected() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderServiceImpl service = createService(builder);

        server.expect(requestTo("https://oauth2.googleapis.com/tokeninfo?access_token=foreign-access-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "google-user-1",
                          "aud": "evil-other-client.apps.googleusercontent.com",
                          "azp": "evil-other-client.apps.googleusercontent.com"
                        }
                        """, MediaType.APPLICATION_JSON));

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("GOOGLE");
        req.setAccessToken("foreign-access-token");

        assertThrows(BadRequestException.class, () -> service.loadUserInfo("GOOGLE", req));
    }

    @Test
    void googleAccessTokenWithMatchingAudienceSucceeds() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderServiceImpl service = createService(builder);

        long futureExp = Instant.now().plusSeconds(3600).getEpochSecond();
        server.expect(requestTo("https://oauth2.googleapis.com/tokeninfo?access_token=valid-access-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "google-user-1",
                          "aud": "%s",
                          "exp": %d
                        }
                        """.formatted(GOOGLE_CLIENT_ID, futureExp), MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://www.googleapis.com/oauth2/v3/userinfo"))
                .andExpect(header("Authorization", "Bearer valid-access-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "google-user-1",
                          "email": "user@evrent.test",
                          "name": "Google User",
                          "email_verified": true
                        }
                        """, MediaType.APPLICATION_JSON));

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("GOOGLE");
        req.setAccessToken("valid-access-token");

        OAuthUserInfo info = service.loadUserInfo("GOOGLE", req);
        assertEquals("google-user-1", info.getProviderId());
        assertEquals("user@evrent.test", info.getEmail());
        assertTrue(Boolean.TRUE.equals(info.getEmailVerified()));
    }

    @Test
    void facebookAccessTokenFromForeignAppMustBeRejected() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderServiceImpl service = createService(builder);

        server.expect(requestTo("https://graph.facebook.com/debug_token?input_token=foreign-fb-token&access_token=1234567890%7Cfb-secret-test"))
                .andRespond(withSuccess("""
                        {
                          "data": {
                            "app_id": "9999999999",
                            "is_valid": true,
                            "user_id": "fb-user-1"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("FACEBOOK");
        req.setAccessToken("foreign-fb-token");

        assertThrows(BadRequestException.class, () -> service.loadUserInfo("FACEBOOK", req));
    }

    @Test
    void facebookAccessTokenWithMatchingAppIdSucceedsWithEmailVerifiedFalse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderServiceImpl service = createService(builder);

        server.expect(requestTo("https://graph.facebook.com/debug_token?input_token=valid-fb-token&access_token=1234567890%7Cfb-secret-test"))
                .andRespond(withSuccess("""
                        {
                          "data": {
                            "app_id": "%s",
                            "is_valid": true,
                            "user_id": "fb-user-1"
                          }
                        }
                        """.formatted(FB_APP_ID), MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://graph.facebook.com/me?fields=id,name,email,picture.type(large)&access_token=valid-fb-token"))
                .andRespond(withSuccess("""
                        {
                          "id": "fb-user-1",
                          "name": "FB User",
                          "email": "fb@evrent.test"
                        }
                        """, MediaType.APPLICATION_JSON));

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("FACEBOOK");
        req.setAccessToken("valid-fb-token");

        OAuthUserInfo info = service.loadUserInfo("FACEBOOK", req);
        assertEquals("fb-user-1", info.getProviderId());
        assertEquals("fb@evrent.test", info.getEmail());
        assertFalse(Boolean.TRUE.equals(info.getEmailVerified()));
    }

    @Test
    void missingOAuthConfigurationMustFailClosed() {
        RestClient.Builder builder = RestClient.builder();
        OAuthProviderServiceImpl service = new OAuthProviderServiceImpl(new ObjectMapper());
        ReflectionTestUtils.setField(service, "googleClientId", "");

        OAuthLoginRequest req = new OAuthLoginRequest();
        req.setProvider("GOOGLE");
        req.setIdToken("any");

        assertThrows(BadRequestException.class, () -> service.loadUserInfo("GOOGLE", req));
    }
}
