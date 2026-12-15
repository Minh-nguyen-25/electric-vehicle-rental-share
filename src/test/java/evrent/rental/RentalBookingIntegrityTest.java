package evrent.rental;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.VehicleType;
import evrent.repository.RentalRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P2: pricing, double-booking, coupon usage and slot release on the real database. */
class RentalBookingIntegrityTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired RentalRepository rentalRepository;

    // TestDataFactory vehicles: hourly 100_000, daily 1_000_000
    private static final LocalDateTime BASE = LocalDateTime.now().plusDays(10).withHour(8).withMinute(0).withSecond(0).withNano(0);

    protected int create(Profile renter, Vehicle v, LocalDateTime start, LocalDateTime end, String coupon) throws Exception {
        String body = coupon == null
                ? """
                  {"vehicleId":"%s","startTime":"%s","endTime":"%s"}
                  """.formatted(v.getId(), start, end)
                : """
                  {"vehicleId":"%s","startTime":"%s","endTime":"%s","couponCode":"%s"}
                  """.formatted(v.getId(), start, end, coupon);
        return mockMvc.perform(post("/rentals")
                        .header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void rentalShorterThan60MinutesIsRejected() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.SCOOTER);
        assertEquals(400, create(renter, v, BASE, BASE.plusMinutes(59), null));
        assertEquals(0, rentalRepository.findByUserId(renter.getId()).size());
    }

    @Test
    void partialHourIsRoundedUpAndDepositIs20Percent() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.SCOOTER);
        assertEquals(201, create(renter, v, BASE, BASE.plusMinutes(61), null));
        Rental r = rentalRepository.findByUserId(renter.getId()).get(0);
        assertEquals(200_000L, r.getTotalAmount());
        assertEquals(40_000L, r.getDepositAmount());
    }

    @Test
    void updateUsesSamePricingAsCreate() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.SCOOTER);
        assertEquals(201, create(renter, v, BASE, BASE.plusHours(2), null));
        Rental r = rentalRepository.findByUserId(renter.getId()).get(0);

        mockMvc.perform(put("/rentals/{id}", r.getId())
                        .header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endTime\":\"%s\"}".formatted(BASE.plusMinutes(150))))
                .andExpect(status().isOk());
        assertEquals(300_000L, rentalRepository.findById(r.getId()).orElseThrow().getTotalAmount());

        mockMvc.perform(put("/rentals/{id}", r.getId())
                        .header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endTime\":\"%s\"}".formatted(BASE.plusMinutes(30))))
                .andExpect(status().isBadRequest());
    }

    List<Rental> rentalsOf(Vehicle v) {
        return rentalRepository.findByVehicleId(v.getId());
    }
}
