package evrent.security;

import evrent.entity.Profile;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Real HTTP against the embedded server. MockMvc has no servlet error dispatch, so it cannot see
 * that sendError(403) is re-dispatched to /error and re-checked as an anonymous request: without
 * the ERROR dispatcher rule an authenticated user without the role got an empty 401 (and the
 * frontend then tried to refresh a perfectly good token).
 */
class ErrorDispatchStatusTest extends AbstractIntegrationTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired
    private TestAuthHelper authHelper;

    @Test
    void authenticatedUserWithoutTheRoleGets403() throws Exception {
        Profile user = authHelper.createVerifiedRenter();

        assertEquals(403, get("/profiles", authHelper.bearerToken(user)), "GET /profiles is ADMIN only");
        assertEquals(403, get("/vehicles/me", authHelper.bearerToken(user)), "GET /vehicles/me is OWNER/ADMIN only");
    }

    @Test
    void adminIsAllowed() throws Exception {
        Profile admin = authHelper.createAdmin();

        assertEquals(200, get("/profiles", authHelper.bearerToken(admin)));
    }

    @Test
    void anonymousStillGets401() throws Exception {
        assertEquals(401, get("/profiles", null));
    }

    private int get(String path, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (bearer != null) {
            request.header("Authorization", bearer);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
