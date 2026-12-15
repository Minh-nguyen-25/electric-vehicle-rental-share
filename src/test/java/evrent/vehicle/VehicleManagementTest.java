package evrent.vehicle;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.repository.VehicleRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P7: an owner manages only their own vehicles; renters and other owners cannot. */
class VehicleManagementTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired VehicleRepository vehicleRepository;

    private String body(String plate) {
        return """
                {"brand":"VinFast","model":"VF 8","vehicleType":"CAR","year":2025,"seats":5,
                 "frameNumber":"FR-%1$s","engineNumber":"EN-%1$s","plateNumber":"%1$s","dailyRate":1200000,
                 "hourlyRate":150000,"conditionNotes":"Tốt","description":"Xe gia đình","pickupAddress":"Hà Nội",
                 "currentLat":21.03,"currentLng":105.85}
                """.formatted(plate);
    }

    @Test
    void ownerCreatesUpdatesAndDeletesOwnVehicleOthersAreRefused() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile otherOwner = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        String plate = "30A-" + UUID.randomUUID().toString().substring(0, 5);

        mockMvc.perform(post("/vehicles").header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON).content(body(plate)))
                .andExpect(status().isForbidden());
        String created = mockMvc.perform(post("/vehicles").header("Authorization", auth.bearerToken(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body(plate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.ownerId").value(owner.getId().toString()))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.data.id");

        String update = body(plate).replace("1200000", "1300000");
        mockMvc.perform(put("/vehicles/{id}", id).header("Authorization", auth.bearerToken(otherOwner))
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/vehicles/{id}", id).header("Authorization", auth.bearerToken(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dailyRate").value(1300000));

        mockMvc.perform(patch("/vehicles/{id}/status", id).param("status", "MAINTENANCE")
                        .header("Authorization", auth.bearerToken(otherOwner)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/vehicles/{id}/status", id).param("status", "MAINTENANCE")
                        .header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MAINTENANCE"));

        String mine = mockMvc.perform(get("/vehicles/me").header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> mineIds = JsonPath.read(mine, "$.data[*].id");
        assertTrue(mineIds.contains(id));

        mockMvc.perform(delete("/vehicles/{id}", id).header("Authorization", auth.bearerToken(otherOwner)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/vehicles/{id}", id).header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk());
        assertTrue(vehicleRepository.findById(UUID.fromString(id)).isEmpty());
    }

    @Test
    void publicListingHidesVehiclesUnderMaintenance() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Vehicle fixing = data.createVehicle(owner, VehicleType.SCOOTER);
        fixing.setStatus(VehicleStatus.MAINTENANCE);
        vehicleRepository.save(fixing);
        Vehicle ready = data.createVehicle(owner, VehicleType.SCOOTER);
        String body = mockMvc.perform(get("/vehicles")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$.data[*].id");
        assertTrue(ids.contains(ready.getId().toString()));
        assertTrue(!ids.contains(fixing.getId().toString()));
    }

    @Test
    void reviewsNeedACompletedRentalOfThatVehicleAndOnlyOncePerRental() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        Profile stranger = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        var upcoming = data.createRental(renter, v, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2), RentalStatus.APPROVED);
        var done = data.createRental(renter, v, LocalDateTime.now().minusDays(5), LocalDateTime.now().minusDays(4), RentalStatus.COMPLETED);
        String review = "{\"rentalId\":\"%s\",\"vehicleId\":\"%s\",\"rating\":5,\"comment\":\"Rất tốt\"}";

        mockMvc.perform(post("/reviews").header("Authorization", auth.bearerToken(renter)).contentType(MediaType.APPLICATION_JSON)
                        .content(review.formatted(upcoming.getId(), v.getId())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/reviews").header("Authorization", auth.bearerToken(stranger)).contentType(MediaType.APPLICATION_JSON)
                        .content(review.formatted(done.getId(), v.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/reviews").header("Authorization", auth.bearerToken(renter)).contentType(MediaType.APPLICATION_JSON)
                        .content(review.formatted(done.getId(), v.getId())))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/reviews").header("Authorization", auth.bearerToken(renter)).contentType(MediaType.APPLICATION_JSON)
                        .content(review.formatted(done.getId(), v.getId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/reviews/vehicle/{id}", v.getId()).header("Authorization", auth.bearerToken(stranger))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        String stats = mockMvc.perform(get("/reviews/owner/{id}/stats", owner.getId()).header("Authorization", auth.bearerToken(stranger)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(5.0, ((Number) JsonPath.read(stats, "$.data.averageRating")).doubleValue());
    }
}
