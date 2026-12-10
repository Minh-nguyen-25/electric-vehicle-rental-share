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
import evrent.integration.VietQRClient;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import evrent.support.ConcurrentTestRunner;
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
    @Autowired private evrent.repository.ProfileRepository profileRepository;
    @MockitoBean private VietQRClient vietQRClient;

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
        for (Profile a : profileRepository.findByRole(Role.ADMIN)) {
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
    void amountMismatchMarksRefundRequiredAndDoesNotComplete() throws Exception {
        Profile admin = authHelper.createAdmin();
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        String txId = tx();
        send(p, txId, p.getAmount() - 1, SECRET).andExpect(status().isOk());
        Payment primary = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.PENDING, primary.getStatus());
        assertEquals(p.getReferenceCode(), primary.getReferenceCode());
        assertEquals(p.getAmount(), primary.getAmount());
        assertNull(primary.getTransactionId());
        List<Payment> refunds = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId()) && !x.getId().equals(p.getId())).toList();
        assertEquals(1, refunds.size());
        assertEquals(PaymentStatus.REFUND_REQUIRED, refunds.get(0).getStatus());
        assertEquals(p.getAmount() - 1, refunds.get(0).getAmount());
        assertEquals(txId, refunds.get(0).getTransactionId());
        assertNull(refunds.get(0).getReferenceCode());
        assertEquals(RentalStatus.AWAITING_PAYMENT,
                rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
        assertEquals(1, refundNotifications(p, admin));
        assertEquals(1, notificationRepository.findAll().stream()
                .filter(n -> "PAYMENT_AMOUNT_MISMATCH".equals(n.getType()) && p.getUserId().equals(n.getUserId()))
                .count());
    }

    @Test
    void correctTransferAfterMismatchCompletesRental() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        send(p, tx(), p.getAmount() - 1, SECRET).andExpect(status().isOk());
        String good = tx();
        send(p, good, p.getAmount(), SECRET).andExpect(status().isOk());
        Payment primary = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.COMPLETED, primary.getStatus());
        assertEquals(good, primary.getTransactionId());
        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
        assertEquals(1, paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())
                        && x.getStatus() == PaymentStatus.REFUND_REQUIRED).count());
    }

    @Test
    void lateBankTransferWithMismatchedAmountStillFlagsRefund() throws Exception {
        Profile admin = authHelper.createAdmin();
        Payment p = newPayment(RentalStatus.CANCELLED);
        send(p, tx(), p.getAmount() + 5, SECRET).andExpect(status().isOk());
        Payment after = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.REFUND_REQUIRED, after.getStatus());
        assertEquals(p.getAmount() + 5, after.getAmount());
        assertEquals(RentalStatus.CANCELLED, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
        assertEquals(1, refundNotifications(p, admin));
    }

    @Test
    void reselectingPaymentAfterRefundRequiredKeepsFlag() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        p.setStatus(PaymentStatus.REFUND_REQUIRED);
        paymentRepository.save(p);
        Mockito.when(vietQRClient.generatePaymentQr(ArgumentMatchers.any(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenReturn(new VietQRClient.VietQRPaymentData("qr", "data:qr"));
        Profile renter = profileRepository.findById(p.getUserId()).orElseThrow();
        mockMvc.perform(post("/payments/rental/" + p.getRentalId())
                        .header("Authorization", authHelper.bearerToken(renter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"BANK_TRANSFER\"}"))
                .andExpect(status().isOk());

        Payment flagged = paymentRepository.findById(p.getId()).orElseThrow();
        assertEquals(PaymentStatus.REFUND_REQUIRED, flagged.getStatus());
        assertNull(flagged.getReferenceCode());
        List<Payment> rows = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())).toList();
        assertEquals(2, rows.size());
        assertEquals(1, rows.stream().filter(x -> x.getStatus() == PaymentStatus.PENDING
                && p.getReferenceCode().equals(x.getReferenceCode())).count());
    }

    @Test
    void concurrentWebhooksWithSameTransactionIdAllReturn200AndStoreOneRow() throws Exception {
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        String txId = tx();
        var results = ConcurrentTestRunner.runConcurrently(5,
                () -> send(p, txId, p.getAmount(), SECRET).andReturn().getResponse().getStatus());
        results.forEach(r -> assertEquals(200, r.value(), String.valueOf(r.error())));
        assertEquals(1, paymentRepository.findAll().stream().filter(x -> txId.equals(x.getTransactionId())).count());
        assertEquals(RentalStatus.ACTIVE, rentalRepository.findById(p.getRentalId()).orElseThrow().getStatus());
    }

    @Test
    void concurrentWebhooksWithDifferentTransactionIdsDoNotLoseATransfer() throws Exception {
        Profile admin = authHelper.createAdmin();
        Payment p = newPayment(RentalStatus.AWAITING_PAYMENT);
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        var results = ConcurrentTestRunner.runConcurrently(2,
                () -> send(p, tx() + "-" + n.incrementAndGet(), p.getAmount(), SECRET)
                        .andReturn().getResponse().getStatus());
        results.forEach(r -> assertEquals(200, r.value(), String.valueOf(r.error())));
        List<Payment> rows = paymentRepository.findAll().stream()
                .filter(x -> x.getRentalId().equals(p.getRentalId())).toList();
        assertEquals(2, rows.size());
        assertEquals(1, rows.stream().filter(x -> x.getStatus() == PaymentStatus.COMPLETED).count());
        assertEquals(1, rows.stream().filter(x -> x.getStatus() == PaymentStatus.REFUND_REQUIRED).count());
        assertEquals(1, refundNotifications(p, admin));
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
