package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.dto.BankTransferWebhookRequest;
import evrent.dto.CreatePaymentRequest;
import evrent.entity.Payment;
import evrent.exception.WebhookAuthenticationException;
import evrent.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @Value("${app.bank-transfer.webhook-secret:}")
    private String bankTransferWebhookSecret;

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Payment>> getPaymentById(@PathVariable UUID id) {
        Payment payment = paymentService.getPaymentById(id);
        return ResponseEntity.ok(ApiResponse.success(payment));
    }

    @GetMapping("/rental/{rentalId}")
    public ResponseEntity<ApiResponse<Payment>> getPaymentByRentalId(@PathVariable UUID rentalId) {
        Payment payment = paymentService.getPaymentByRentalId(rentalId);
        return ResponseEntity.ok(ApiResponse.success(payment));
    }

    @PostMapping("/rental/{rentalId}")
    public ResponseEntity<ApiResponse<Payment>> createPaymentForRental(
            @PathVariable UUID rentalId,
            @Valid @RequestBody CreatePaymentRequest request) {
        Payment payment = paymentService.createPaymentForRental(rentalId, request);
        return ResponseEntity.ok(ApiResponse.success(payment, "Payment method selected"));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<ApiResponse<Payment>> confirmPayment(@PathVariable UUID id) {
        Payment confirmed = paymentService.confirmPayment(id);
        return ResponseEntity.ok(ApiResponse.success(confirmed, "Payment confirmed successfully"));
    }

    @PostMapping("/webhook/bank-transfer")
    public ResponseEntity<ApiResponse<Payment>> handleBankTransferWebhook(
            @RequestHeader(value = "X-Webhook-Secret", required = false) String webhookSecret,
            @Valid @RequestBody BankTransferWebhookRequest request) {
        verifyWebhookSecret(webhookSecret);
        Payment confirmed;
        try {
            confirmed = paymentService.handleBankTransferWebhook(request);
        } catch (DataIntegrityViolationException ex) {
            // Concurrent delivery of the same transaction id lost the unique-index race: treat as replay.
            confirmed = paymentService.getPaymentByTransactionId(request.getTransactionId());
        }
        return ResponseEntity.ok(ApiResponse.success(confirmed, "Bank transfer processed"));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<Payment>>> getPaymentsByUserId(@PathVariable UUID userId) {
        List<Payment> payments = paymentService.getPaymentsByUserId(userId);
        return ResponseEntity.ok(ApiResponse.success(payments));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<Payment>>> getMyPayments() {
        List<Payment> payments = paymentService.getMyPayments();
        return ResponseEntity.ok(ApiResponse.success(payments));
    }

    private void verifyWebhookSecret(String providedSecret) {
        if (bankTransferWebhookSecret == null || bankTransferWebhookSecret.isBlank()) {
            // Fail closed: an unconfigured secret must never accept webhooks.
            throw new WebhookAuthenticationException("Bank transfer webhook secret is not configured");
        }
        byte[] expected = bankTransferWebhookSecret.getBytes(StandardCharsets.UTF_8);
        byte[] provided = (providedSecret == null ? "" : providedSecret).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, provided)) {
            throw new WebhookAuthenticationException("Invalid webhook secret");
        }
    }
}
