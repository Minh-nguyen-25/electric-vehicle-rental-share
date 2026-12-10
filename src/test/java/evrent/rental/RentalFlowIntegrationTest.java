package evrent.rental;

import evrent.entity.Payment;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.PaymentStatus;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.repository.PaymentRepository;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RentalFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired RentalRepository rentalRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired VehicleRepository vehicleRepository;

    private Rental rental(Profile renter, Vehicle v, RentalStatus status, LocalDateTime start, LocalDateTime end) {
        return data.createRental(renter, v, start, end, status);
    }

    private Payment selectPayment(Profile renter, Rental r, String method, int expectedStatus) throws Exception {
        mockMvc.perform(post("/payments/rental/{id}", r.getId())
                        .header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"" + method + "\"}"))
                .andExpect(status().is(expectedStatus));
        return paymentRepository.findByRentalId(r.getId()).orElse(null);
    }

    @Test
    void createdRentalStartsPendingApproval() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        String body = """
                {"vehicleId":"%s","startTime":"%s","endTime":"%s"}
                """.formatted(v.getId(), LocalDateTime.now().plusDays(5).withNano(0), LocalDateTime.now().plusDays(6).withNano(0));
        mockMvc.perform(post("/rentals")
                        .header("Authorization", auth.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        var rentals = rentalRepository.findByUserId(renter.getId());
        assertEquals(1, rentals.size());
        assertEquals(RentalStatus.PENDING_APPROVAL, rentals.get(0).getStatus());
    }

    @Test
    void cashPaymentDoesNotActivateRental() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.APPROVED, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));

        Payment p = selectPayment(renter, r, "CASH", 200);

        assertEquals(RentalStatus.APPROVED, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
        assertEquals(PaymentStatus.PENDING, p.getStatus());
        assertNotEquals(VehicleStatus.RENTED, vehicleRepository.findById(v.getId()).orElseThrow().getStatus());
    }

    @Test
    void cashPaymentOnPendingApprovalIsRejected() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.PENDING_APPROVAL, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));

        selectPayment(renter, r, "CASH", 409);

        assertEquals(RentalStatus.PENDING_APPROVAL, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
    }

    @Test
    void ownerConfirmsCashActivatesRental() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.APPROVED, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));
        Payment p = selectPayment(renter, r, "CASH", 200);

        mockMvc.perform(post("/payments/{id}/confirm", p.getId())
                        .header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk());

        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
        assertEquals(PaymentStatus.COMPLETED, paymentRepository.findById(p.getId()).orElseThrow().getStatus());
        assertEquals(VehicleStatus.RENTED, vehicleRepository.findById(v.getId()).orElseThrow().getStatus());
    }

    @Test
    void ownerCannotSetCompletedRentalBackToActive() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.COMPLETED, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2));

        mockMvc.perform(patch("/rentals/{id}/status", r.getId())
                        .param("status", "ACTIVE")
                        .header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isConflict());

        assertEquals(RentalStatus.COMPLETED, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
    }

    @Test
    void returnVehicleWorksForActiveRental() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        // ended 2h30m ago -> 3 late hours * (100_000 * 1.5)
        Rental r = rental(renter, v, RentalStatus.ACTIVE, LocalDateTime.now().minusHours(10), LocalDateTime.now().minusMinutes(150));

        mockMvc.perform(post("/rentals/{id}/return", r.getId())
                        .header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isOk());

        Rental after = rentalRepository.findById(r.getId()).orElseThrow();
        assertEquals(RentalStatus.COMPLETED, after.getStatus());
        assertEquals(450_000L, after.getLateFee());
        assertNotNull(after.getActualReturnTime());
    }

    @Test
    void returnVehicleOnApprovedRentalIsRejected() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.APPROVED, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));

        mockMvc.perform(post("/rentals/{id}/return", r.getId())
                        .header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isConflict());

        assertEquals(RentalStatus.APPROVED, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
    }

    @Test
    void paymentDoneOnPendingApprovalReturns409() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.PENDING_APPROVAL, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));

        mockMvc.perform(post("/rentals/{id}/payment-done", r.getId())
                        .header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isConflict());
    }

    @Test
    void ownerConfirmPaymentActivatesAwaitingPaymentRental() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.APPROVED, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));
        Payment p = selectPayment(renter, r, "BANK_TRANSFER", 200);
        assertEquals(RentalStatus.AWAITING_PAYMENT, rentalRepository.findById(r.getId()).orElseThrow().getStatus());

        mockMvc.perform(post("/rentals/{id}/payment-done", r.getId())
                        .header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/rentals/{id}/confirm-payment", r.getId())
                        .header("Authorization", auth.bearerToken(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCode\":\"whatever\"}"))
                .andExpect(status().isOk());

        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
        Payment after = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.COMPLETED, after.getStatus());
        assertNotNull(after.getPaidAt());
        assertEquals(VehicleStatus.RENTED, vehicleRepository.findById(v.getId()).orElseThrow().getStatus());
    }

    @Test
    void cashSelectionWhileAwaitingPaymentReturns409() throws Exception {
        Profile renter = auth.createVerifiedRenter();
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = rental(renter, v, RentalStatus.APPROVED, LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(3));
        selectPayment(renter, r, "BANK_TRANSFER", 200);

        selectPayment(renter, r, "CASH", 409);

        assertEquals(RentalStatus.AWAITING_PAYMENT, rentalRepository.findById(r.getId()).orElseThrow().getStatus());
    }
}
