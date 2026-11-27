package evrent.auth;

import evrent.controller.TripPostController;
import evrent.controller.VehicleController;
import evrent.entity.Profile;
import evrent.enums.Role;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityConfigOrderingTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @MockitoSpyBean
    private VehicleController vehicleController;

    @MockitoSpyBean
    private TripPostController tripPostController;

    @Test
    void vehiclesMeAndTripPostsMeMustBeBlockedAtSecurityFilterBeforeReachingController() throws Exception {
        mockMvc.perform(get("/vehicles/me"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(vehicleController);

        Profile renter = testAuthHelper.createUser(Role.USER, true, true, false);
        mockMvc.perform(get("/vehicles/me")
                        .header("Authorization", testAuthHelper.bearerToken(renter)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(vehicleController);

        mockMvc.perform(get("/trip-posts/me"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(tripPostController);
    }

    @Test
    void publicVehicleAndTripPostSearchEndpointsRemainAccessible() throws Exception {
        mockMvc.perform(get("/vehicles"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/vehicles/nearby")
                        .param("lat", "21.0285")
                        .param("lng", "105.8048"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/trip-posts/search"))
                .andExpect(status().isOk());
    }
}
