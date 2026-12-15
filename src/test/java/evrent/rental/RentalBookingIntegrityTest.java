package evrent.rental;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.VehicleType;
import evrent.entity.Coupon;
import evrent.entity.TripBooking;
import evrent.entity.TripPost;
import evrent.enums.DiscountType;
import evrent.enums.GenderPreference;
import evrent.enums.RentalStatus;
import evrent.enums.TripBookingStatus;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.enums.VehicleStatus;
import evrent.repository.CouponRepository;
import evrent.repository.TripBookingRepository;
import evrent.repository.TripPostRepository;
import evrent.repository.VehicleRepository;
import evrent.service.RentalTimeoutService;
import evrent.service.VehicleSlotReservationService;
import java.sql.Timestamp;
import java.util.UUID;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P2: pricing, double-booking, coupon usage and slot release on the real database. */
class RentalBookingIntegrityTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired RentalRepository rentalRepository;
    @Autowired CouponRepository couponRepository;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired TripPostRepository tripPostRepository;
    @Autowired TripBookingRepository tripBookingRepository;
    @Autowired RentalTimeoutService timeoutService;
    @Autowired VehicleSlotReservationService slotService;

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

    private Coupon coupon(int maxUses) {
        return couponRepository.save(Coupon.builder()
                .code("P2" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .discountType(DiscountType.PERCENT)
                .discountValue(10.0)
                .maxUses(maxUses)
                .usedCount(0)
                .isActive(true)
                .build());
    }

    private int usedCount(Coupon c) {
        return couponRepository.findById(c.getId()).orElseThrow().getUsedCount();
    }

    @Test
    void couponUsesCannotExceedMaxUnderConcurrencyAndCancelGivesUseBack() throws Exception {
        Coupon c = coupon(3);
        List<Profile> renters = java.util.stream.IntStream.range(0, 8).mapToObj(i -> auth.createVerifiedRenter()).toList();
        Profile owner = auth.createVerifiedOwner();
        List<Vehicle> vehicles = java.util.stream.IntStream.range(0, 8).mapToObj(i -> data.createVehicle(owner, VehicleType.SCOOTER)).toList();
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();

        var results = ConcurrentTestRunner.runConcurrently(8, () -> {
            int i = next.getAndIncrement();
            return create(renters.get(i), vehicles.get(i), BASE, BASE.plusHours(2), c.getCode());
        });
        long created = results.stream().filter(r -> Integer.valueOf(201).equals(r.value())).count();
        assertEquals(3, created, "only maxUses bookings may use the coupon: " + results);
        assertEquals(3, usedCount(c));

        Rental booked = renters.stream().flatMap(r -> rentalRepository.findByUserId(r.getId()).stream()).findFirst().orElseThrow();
        mockMvc.perform(post("/rentals/{id}/cancel", booked.getId())
                        .header("Authorization", auth.bearerToken(profileOf(renters, booked))))
                .andExpect(status().isOk());
        assertEquals(2, usedCount(c));
    }

    private Profile profileOf(List<Profile> renters, Rental r) {
        return renters.stream().filter(p -> p.getId().equals(r.getUserId())).findFirst().orElseThrow();
    }

    @Test
    void rejectAndTimeoutFreeTheSlotForTheNextRenter() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Profile first = auth.createVerifiedRenter();
        Profile second = auth.createVerifiedRenter();
        Profile third = auth.createVerifiedRenter();

        assertEquals(201, create(first, v, BASE, BASE.plusHours(3), null));
        assertEquals(409, create(second, v, BASE, BASE.plusHours(3), null));

        Rental r1 = rentalRepository.findByUserId(first.getId()).get(0);
        mockMvc.perform(post("/rentals/{id}/reject", r1.getId())
                        .header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk());
        assertEquals(201, create(second, v, BASE, BASE.plusHours(3), null));

        // Payment timeout must free the slot as well (Redis included).
        Rental r2 = rentalRepository.findByUserId(second.getId()).get(0);
        jdbcTemplate.update("UPDATE rentals SET status = 'AWAITING_PAYMENT', awaiting_payment_since = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now().minusMinutes(20)), r2.getId());
        timeoutService.cancelExpiredRentals();
        assertEquals(RentalStatus.CANCELLED, rentalRepository.findById(r2.getId()).orElseThrow().getStatus());
        assertEquals(201, create(third, v, BASE, BASE.plusHours(3), null));
    }

    @Test
    void longRunningActiveRentalStaysBlockedInRedis() {
        Profile renter = auth.createVerifiedRenter();
        Vehicle v = data.createVehicle(auth.createVerifiedOwner(), VehicleType.CAR);
        LocalDateTime now = LocalDateTime.now();
        data.createRental(renter, v, now.minusDays(2), now.plusDays(2), RentalStatus.ACTIVE);
        stringRedisTemplate.delete("vehicle:slots:" + v.getId());

        assertFalse(slotService.tryReserveSlot(v.getId(), UUID.randomUUID(), now.plusDays(1), now.plusDays(1).plusHours(2), 120),
                "a rental that started 2 days ago and is still running must keep blocking its slot");
    }

    @Test
    void cancellingAFutureRentalDoesNotFreeAVehicleThatIsCurrentlyRented() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.SCOOTER);
        Profile current = auth.createVerifiedRenter();
        Profile future = auth.createVerifiedRenter();
        LocalDateTime now = LocalDateTime.now();
        data.createRental(current, v, now.minusHours(1), now.plusHours(3), RentalStatus.ACTIVE);
        v.setStatus(VehicleStatus.RENTED);
        vehicleRepository.save(v);

        assertEquals(201, create(future, v, BASE, BASE.plusHours(2), null));
        Rental futureRental = rentalRepository.findByUserId(future.getId()).get(0);
        mockMvc.perform(post("/rentals/{id}/cancel", futureRental.getId())
                        .header("Authorization", auth.bearerToken(future)))
                .andExpect(status().isOk());

        assertEquals(VehicleStatus.RENTED, vehicleRepository.findById(v.getId()).orElseThrow().getStatus());
    }

    @Test
    void concurrentAcceptsCannotOversellTripSeats() throws Exception {
        Profile driver = auth.createVerifiedRenter();
        TripPost post = tripPostRepository.save(TripPost.builder()
                .authorId(driver.getId())
                .postType(TripPostType.DRIVER_OFFER)
                .originName("Hanoi").destinationName("Hai Phong")
                .departureTime(LocalDateTime.now().plusDays(1))
                .vehicleType(TripVehicleType.XE_DIEN_4_CHO)
                .totalSeats(1).availableSeats(1)
                .genderPreference(GenderPreference.ALL)
                .status(TripPostStatus.OPEN)
                .build());
        List<TripBooking> bookings = java.util.stream.IntStream.range(0, 4).mapToObj(i -> tripBookingRepository.save(TripBooking.builder()
                .postId(post.getId())
                .passengerId(auth.createVerifiedRenter().getId())
                .seatsBooked(1)
                .status(TripBookingStatus.REQUESTED)
                .build())).toList();
        String token = auth.bearerToken(driver);
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();

        var results = ConcurrentTestRunner.runConcurrently(4, () -> mockMvc.perform(
                        post("/trip-bookings/{id}/accept", bookings.get(next.getAndIncrement()).getId())
                                .header("Authorization", token))
                .andReturn().getResponse().getStatus());

        long accepted = results.stream().filter(r -> Integer.valueOf(200).equals(r.value())).count();
        assertEquals(1, accepted, "only one passenger fits: " + results);
        assertEquals(0, tripPostRepository.findById(post.getId()).orElseThrow().getAvailableSeats());
        assertEquals(1, tripBookingRepository.findByPostId(post.getId()).stream()
                .filter(b -> b.getStatus() == TripBookingStatus.ACCEPTED).count());
    }

    List<Rental> rentalsOf(Vehicle v) {
        return rentalRepository.findByVehicleId(v.getId());
    }
}
