package evrent.tracking;

import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.VehicleType;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocationTrackingSecurityTest extends AbstractIntegrationTest {

    @Autowired private TestAuthHelper auth;
    @Autowired private TestDataFactory data;
    @Autowired private ObjectMapper objectMapper;

    private String body(UUID vehicleId, double speed, int battery) {
        return """
                {"vehicleId":"%s","latitude":21.0,"longitude":105.8,"speedKmh":%s,"batteryPercent":%d}
                """.formatted(vehicleId, speed, battery);
    }

    @Test
    void locationPushRequiresDeviceKeyOrOwnerJwt() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile otherOwner = auth.createVerifiedOwner();
        Vehicle vehicle = data.createVehicle(owner, VehicleType.CAR);

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .content(body(vehicle.getId(), 10, 50)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", auth.bearerToken(otherOwner))
                        .content(body(vehicle.getId(), 10, 50)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", auth.bearerToken(owner))
                        .content(body(vehicle.getId(), 10, 50)))
                .andExpect(status().isOk());

        String response = mockMvc.perform(post("/vehicles/{id}/device-key", vehicle.getId())
                        .header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        String key = json.get("data").get("deviceKey").asString();

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Key", key)
                        .content(body(vehicle.getId(), 10, 50)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Key", "evk_wrong")
                        .content(body(vehicle.getId(), 10, 50)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTelemetryAndUnknownVehicleAreRejected() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Vehicle vehicle = data.createVehicle(owner, VehicleType.CAR);
        String token = auth.bearerToken(owner);

        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", token).content(body(vehicle.getId(), -10, 50)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", token).content(body(vehicle.getId(), 10, 150)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/tracking/location").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", token).content(body(UUID.randomUUID(), 10, 50)))
                .andExpect(status().isNotFound());
    }
}
