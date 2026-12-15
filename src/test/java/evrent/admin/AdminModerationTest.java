package evrent.admin;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P7: report handling, ban/unban with session revocation, dashboards, all admin-only and audited. */
class AdminModerationTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired ProfileRepository profileRepository;

    @Test
    void reportIsReviewedAndTheReportedUserBannedThenUnbanned() throws Exception {
        Profile reporter = auth.createVerifiedRenter();
        Profile reported = auth.createVerifiedRenter();
        String admin = auth.bearerToken(auth.createAdmin());
        String reportedToken = auth.bearerToken(reported);

        String created = mockMvc.perform(post("/reports").header("Authorization", auth.bearerToken(reporter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportedUserId\":\"" + reported.getId() + "\",\"reason\":\"Lừa đảo\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String reportId = JsonPath.read(created, "$.data.id");

        mockMvc.perform(get("/admin/reports").header("Authorization", reportedToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/reports").param("status", "PENDING").header("Authorization", admin))
                .andExpect(status().isOk());
        mockMvc.perform(put("/admin/reports/{id}", reportId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\",\"adminNotes\":\"Đã xác minh\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/admin/users/{id}/ban", reported.getId()).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Lừa đảo\"}"))
                .andExpect(status().isOk());
        assertTrue(profileRepository.findById(reported.getId()).orElseThrow().getBanned());
        mockMvc.perform(get("/profiles/me").header("Authorization", reportedToken)).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/admin/users/{id}/unban", reported.getId()).header("Authorization", admin))
                .andExpect(status().isOk());
        assertFalse(profileRepository.findById(reported.getId()).orElseThrow().getBanned());

        mockMvc.perform(get("/admin/audit-logs").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isNotEmpty());
    }

    @Test
    void dashboardsRespondForAdminsOnly() throws Exception {
        String admin = auth.bearerToken(auth.createAdmin());
        for (String path : new String[] {"/admin/dashboard/stats", "/admin/owners/low-rated", "/admin/users/frequently-reported"}) {
            mockMvc.perform(get(path).header("Authorization", admin)).andExpect(status().isOk());
            mockMvc.perform(get(path).header("Authorization", auth.bearerToken(auth.createVerifiedOwner())))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/admin/revenue/owners").param("month", "1").param("year", "2026").header("Authorization", admin))
                .andExpect(status().isOk());
    }
}
