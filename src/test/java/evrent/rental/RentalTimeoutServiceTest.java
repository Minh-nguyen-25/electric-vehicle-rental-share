package evrent.rental;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.repository.RentalRepository;
import evrent.service.RentalTimeoutService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RentalTimeoutServiceTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired RentalRepository rentalRepository;
    @Autowired RentalTimeoutService timeoutService;

    private Rental make(RentalStatus status, LocalDateTime start, LocalDateTime createdAt, LocalDateTime updatedAt) {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = data.createRental(renter, v, start, start.plusDays(1), status);
        jdbcTemplate.update("UPDATE rentals SET created_at = ?, updated_at = ? WHERE id = ?",
                Timestamp.valueOf(createdAt), Timestamp.valueOf(updatedAt), r.getId());
        return r;
    }

    private RentalStatus run(Rental r) {
        timeoutService.cancelExpiredRentals();
        return rentalRepository.findById(r.getId()).orElseThrow().getStatus();
    }

    @Test
    void pendingApprovalSurvives15Minutes() {
        LocalDateTime t = LocalDateTime.now().minusMinutes(20);
        Rental r = make(RentalStatus.PENDING_APPROVAL, LocalDateTime.now().plusDays(1), t, t);
        assertEquals(RentalStatus.PENDING_APPROVAL, run(r));
    }

    @Test
    void pendingApprovalExpiresAt24h() {
        LocalDateTime t = LocalDateTime.now().minusHours(25);
        Rental r = make(RentalStatus.PENDING_APPROVAL, LocalDateTime.now().plusDays(3), t, t);
        assertEquals(RentalStatus.CANCELLED, run(r));
    }

    @Test
    void pendingApprovalExpiresWhenStartTimeReached() {
        LocalDateTime t = LocalDateTime.now().minusHours(1);
        Rental r = make(RentalStatus.PENDING_APPROVAL, LocalDateTime.now().minusMinutes(1), t, t);
        assertEquals(RentalStatus.CANCELLED, run(r));
    }

    @Test
    void awaitingPaymentExpiryCountsFromApprovalNotCreation() {
        LocalDateTime created = LocalDateTime.now().minusHours(2);
        Rental fresh = make(RentalStatus.AWAITING_PAYMENT, LocalDateTime.now().plusDays(1), created, LocalDateTime.now().minusMinutes(5));
        Rental stale = make(RentalStatus.AWAITING_PAYMENT, LocalDateTime.now().plusDays(1), created, LocalDateTime.now().minusMinutes(16));
        timeoutService.cancelExpiredRentals();
        assertEquals(RentalStatus.AWAITING_PAYMENT, rentalRepository.findById(fresh.getId()).orElseThrow().getStatus());
        assertEquals(RentalStatus.CANCELLED, rentalRepository.findById(stale.getId()).orElseThrow().getStatus());
    }
}
