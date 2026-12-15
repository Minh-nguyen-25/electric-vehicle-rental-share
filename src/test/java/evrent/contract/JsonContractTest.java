package evrent.contract;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P7: the exact field sets the frontend relies on. A failure here means a response shape changed:
 * update the frontend (and this list) deliberately, or revert the change. Also catches new leaks.
 */
class JsonContractTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;

    private static final Set<String> PROFILE_SUMMARY = Set.of("id", "fullName", "companyName", "avatarUrl", "phone", "role",
            "isVerified", "gender", "tripCompletedCount");

    @SuppressWarnings("unchecked")
    private static Set<String> keys(String json, String path) {
        return ((Map<String, Object>) JsonPath.read(json, path)).keySet();
    }

    @Test
    void loginResponse() throws Exception {
        Profile user = auth.createVerifiedRenter();
        String body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user.getEmail() + "\",\"password\":\"TestPass@123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(Set.of("token", "refreshToken", "tokenType", "expiresIn", "expiresInDays", "profile"),
                nonNull(body, "$.data"));
        assertEquals(Set.of(), intersection(keys(body, "$.data.profile"), Set.of("password", "passwordHash", "tokenVersion")));
    }

    @Test
    void vehicleAndRentalResponses() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        var rental = data.createRental(renter, v, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2), RentalStatus.APPROVED);

        String vehicle = mockMvc.perform(get("/vehicles/{id}", v.getId()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(Set.of("id", "ownerId", "owner", "brand", "model", "vehicleType", "year", "seats", "frameNumber",
                "engineNumber", "plateNumber", "batteryCapacity", "rangeKm", "dailyRate", "hourlyRate", "status",
                "conditionNotes", "description", "pickupAddress", "imageUrl", "images", "currentLat", "currentLng",
                "homeLat", "homeLng", "distanceKm", "currentLocationUpdatedAt", "createdAt", "updatedAt"),
                keys(vehicle, "$.data"));
        assertEquals(PROFILE_SUMMARY, keys(vehicle, "$.data.owner"));
        assertNull(JsonPath.read(vehicle, "$.data.owner.phone"), "owner phone is not public");
        assertNull(JsonPath.read(vehicle, "$.data.frameNumber"), "frame number is not public");

        String r = mockMvc.perform(get("/rentals/{id}", rental.getId()).header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(Set.of("id", "userId", "renter", "vehicleId", "ownerId", "owner", "vehicle", "startTime", "endTime",
                "actualReturnTime", "pickupLocation", "returnLocation", "totalAmount", "depositAmount", "lateFee",
                "couponCode", "discountAmount", "status", "notes", "reviewId", "awaitingPaymentSince", "createdAt",
                "updatedAt"), keys(r, "$.data"));
        assertEquals(PROFILE_SUMMARY, keys(r, "$.data.renter"));
        assertEquals(owner.getPhone(), (String) JsonPath.read(r, "$.data.owner.phone"), "renter reaches the owner through the rental");
    }

    @SuppressWarnings("unchecked")
    private static Set<String> nonNull(String json, String path) {
        Map<String, Object> m = JsonPath.read(json, path);
        return m.entrySet().stream().filter(e -> e.getValue() != null).map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private static Set<String> intersection(Set<String> a, Set<String> b) {
        return a.stream().filter(b::contains).collect(Collectors.toSet());
    }
}
