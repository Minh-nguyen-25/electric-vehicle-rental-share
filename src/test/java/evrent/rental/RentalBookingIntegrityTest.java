package evrent.rental;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.VehicleType;
import evrent.enums.RentalStatus;
import evrent.repository.RentalRepository;
import evrent.support.ConcurrentTestRunner;
import org.springframework.dao.DataIntegrityViolationException;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    @Test
    void concurrentOverlappingBookingsOnlyOneWins() throws Exception {
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.CAR);
        List<Profile> renters = java.util.stream.IntStream.range(0, 8).mapToObj(i -> auth.createVerifiedRenter()).toList();
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();

        var results = ConcurrentTestRunner.runConcurrently(8, () -> {
            Profile renter = renters.get(next.getAndIncrement());
            return create(renter, v, BASE, BASE.plusHours(3), null);
        });

        long created = results.stream().filter(r -> Integer.valueOf(201).equals(r.value())).count();
        long conflicts = results.stream().filter(r -> Integer.valueOf(409).equals(r.value())).count();
        assertEquals(1, created, "exactly one booking may win: " + results);
        assertEquals(7, conflicts, "the others must get 409: " + results);
        assertEquals(1, rentalsOf(v).size());
    }

    @Test
    void databaseRejectsOverlapEvenWhenRedisIsBypassed() {
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.CAR);
        data.createRental(renter, v, BASE, BASE.plusHours(2), RentalStatus.APPROVED);

        // Starts inside the 120-minute buffer after the first rental.
        assertThrows(DataIntegrityViolationException.class, () ->
                data.createRental(renter, v, BASE.plusHours(3), BASE.plusHours(4), RentalStatus.PENDING_APPROVAL));
        // Starts exactly when the buffer ends: allowed.
        data.createRental(renter, v, BASE.plusHours(4), BASE.plusHours(5), RentalStatus.PENDING_APPROVAL);
        // Terminal statuses do not hold a slot.
        data.createRental(renter, v, BASE, BASE.plusHours(2), RentalStatus.CANCELLED);
    }

    List<Rental> rentalsOf(Vehicle v) {
        return rentalRepository.findByVehicleId(v.getId());
    }
}
