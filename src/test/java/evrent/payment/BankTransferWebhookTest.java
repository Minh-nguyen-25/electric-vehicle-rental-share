package evrent.payment;

import evrent.entity.Notification;
import evrent.entity.Payment;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.PaymentMethod;
import evrent.enums.PaymentStatus;
import evrent.enums.PaymentType;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.enums.VehicleType;
import evrent.repository.NotificationRepository;
import evrent.repository.PaymentRepository;
import evrent.repository.RentalRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BankTransferWebhookTest extends AbstractIntegrationTest {

    private static final String SECRET = "test-bank-webhook-secret";

    @Autowired private TestAuthHelper authHelper;
    @Autowired private TestDataFactory dataFactory;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private RentalRepository rentalRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ObjectMapper objectMapper;

    private Payment newPayment(RentalStatus rentalStatus) {
        Profile renter = authHelper.createVerifiedRenter();
        Profile owner = authHelper.createVerifiedOwner();
        Vehicle vehicle = dataFactory.createVehicle(owner, VehicleType.CAR);
        Rental rental = dataFactory.createRental(renter, vehicle,
                LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2), rentalStatus);
        String ref = "EVR" + rental.getId().toString().replace("-", "").substring(0, 12).toUpperCase();
        return paymentRepository.save(Payment.builder()
                .rentalId(rental.getId())
                .userId(renter.getId())
                .amount(rental.getTotalAmount())
                .method(PaymentMethod.BANK_TRANSFER)
                .paymentType(PaymentType.RENTAL)
                .referenceCode(ref)
                .transferContent("EVRENT " + ref)
                .status(PaymentStatus.PENDING)
                .build());
    }

    private ResultActions send(Payment p, String txId, long amount, String secret) throws Exception {
        var req = post("/payments/webhook/bank-transfer").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "transactionId", txId,
                        "transferContent", p.getTransferContent(),
                        "amount", amount)));
        if (secret != null) req.header("X-Webhook-Secret", secret);
        return mockMvc.perform(req);
    }

    private String tx() {
        return "TX-" + UUID.randomUUID();
    }

    @Test
    void wrongSecretReturns401() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        send(p, tx(), p.getAmount(), "wrong").andExpect(status().isUnauthorized());
        send(p, tx(), p.getAmount(), null).andExpect(status().isUnauthorized());
        assertEquals(PaymentStatus.PENDING, paymentRepository.findById(p.getId()).orElseThrow().getStatus());
    }

    @Test
    void bankWebhookReplayIsIdempotent() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        String txId = tx();
        send(p, txId, p.getAmount(), SECRET).andExpect(status().isOk());
        Payment first = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.COMPLETED, first.getStatus());
        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());

        send(p, txId, p.getAmount(), SECRET).andExpect(status().isOk());
        Payment second = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(first.getPaidAt(), second.getPaidAt());
        List<Payment> rows = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())).toList();
        assertEquals(1, rows.size());
        assertEquals(PaymentStatus.COMPLETED, rows.get(0).getStatus());
    }

    @Test
    void lateBankTransferOnCancelledRentalMarksRefundRequired() throws Exception {
        Profile admin = authHelper.createAdmin();
        Payment p = newPayment(RentalStatus.CANCELLED);
        String txId = tx();
        send(p, txId, p.getAmount(), SECRET).andExpect(status().isOk());

        Payment after = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.REFUND_REQUIRED, after.getStatus());
        assertEquals(txId, after.getTransactionId());
        assertNotNull(after.getPaidAt());
        assertEquals(RentalStatus.CANCELLED, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());

        assertEquals(1, refundNotifications(p, admin));
        // every admin in the system is notified
        for (Profile a : adminsOf()) {
            assertTrue(refundNotifications(p, a) >= 1);
        }

        // replay: no new notification, no change
        send(p, txId, p.getAmount(), SECRET).andExpect(status().isOk());
        assertEquals(1, refundNotifications(p, admin));
    }

    @Test
    void doublePaymentWithDifferentTransactionIdDoesNotOverwriteFirst() throws Exception {
        Profile admin = authHelper.createAdmin();
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        String first = tx();
        send(p, first, p.getAmount(), SECRET).andExpect(status().isOk());
        String second = tx();
        send(p, second, p.getAmount(), SECRET).andExpect(status().isOk());

        Payment original = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.COMPLETED, original.getStatus());
        assertEquals(first, original.getTransactionId());
        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
        List<Payment> rows = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())).toList();
        assertEquals(2, rows.size());
        assertTrue(rows.stream().anyMatch(x -> x.getStatus() == PaymentStatus.REFUND_REQUIRED
                && second.equals(x.getTransactionId())));
        assertEquals(1, refundNotifications(p, admin));
        // replay of the second transfer is a no-op
        send(p, second, p.getAmount(), SECRET).andExpect(status().isOk());
        assertEquals(2, paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())).count());
        assertEquals(1, refundNotifications(p, admin));
    }

    @Test
    void amountMismatchReturns400AndDoesNotComplete() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        send(p, tx(), p.getAmount() - 1, SECRET).andExpect(status().isBadRequest());
        assertEquals(PaymentStatus.PENDING, paymentRepository.findById(p.getId()).orElseThrow().getStatus());
        assertEquals(RentalStatus.AWAITING_PAYMENT,
                rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
    }

    private List<Profile> adminsOf() {
        return authHelperProfiles();
    }

    @Autowired private evrent.repository.ProfileRepository profileRepository;

    private List<Profile> authHelperProfiles() {
        return profileRepository.findByRole(Role.ADMIN);
    }

    private long refundNotifications(Payment p, Profile admin) {
        List<String> paymentIds = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId()))
                .map(x -> x.getId().toString()).toList();
        return notificationRepository.findAll().stream()
                .filter(n -> "PAYMENT_REFUND_REQUIRED".equals(n.getType())
                        && admin.getId().equals(n.getUserId())
                        && paymentIds.contains(n.getReferenceId()))
                .count();
    }
}
