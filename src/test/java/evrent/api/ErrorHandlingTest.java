package evrent.api;

import evrent.entity.Profile;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P3-2: client mistakes are 4xx with safe messages, never 500 with internals. */
class ErrorHandlingTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;

    @Test
    void malformedJsonIs400WithoutParserDetails() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        mockMvc.perform(post("/rentals").header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleId\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(content().string(not(containsString("Jackson"))))
                .andExpect(content().string(not(containsString("tools.jackson"))));
    }

    @Test
    void badUuidInPathIs400() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        mockMvc.perform(get("/rentals/not-a-uuid").header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("UUID string"))));
    }

    @Test
    void invalidEnumQueryParamIs400() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        mockMvc.perform(get("/rentals/owner").param("status", "NOPE").header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrongMethodIs405() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/auth/login"))
                .andExpect(status().isMethodNotAllowed());
    }
}
