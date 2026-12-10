package evrent.controller;

import evrent.entity.CommissionInvoice;
import evrent.enums.CommissionStatus;
import evrent.integration.payos.PayOSSignatureVerifier;
import evrent.repository.CommissionInvoiceRepository;
import evrent.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final CommissionInvoiceRepository commissionInvoiceRepository;
    private final NotificationService notificationService;
    private final PayOSSignatureVerifier signatureVerifier;

    @PostMapping("/payos")
    public ResponseEntity<Map<String, Object>> handlePayOSWebhook(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);

        Object orderCodeForLog = null;
        try {
            if (!(payload.get("data") instanceof Map<?, ?> rawData)) {
                log.warn("PayOS webhook rejected: missing data");
                return ResponseEntity.ok(response);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) rawData;
            orderCodeForLog = data.get("orderCode");

            Object signature = payload.get("signature");
            if (!(signature instanceof String receivedSignature)
                    || !signatureVerifier.verify(data, receivedSignature)) {
                log.warn("PayOS webhook rejected: invalid or missing signature, orderCode={}", orderCodeForLog);
                return ResponseEntity.ok(response);
            }

            if (!"00".equals(payload.get("code"))) {
                return ResponseEntity.ok(response);
            }

            if (!(data.get("orderCode") instanceof Number orderCodeNum)
                    || !(data.get("amount") instanceof Number amountNum)) {
                log.warn("PayOS webhook rejected: missing orderCode or amount, orderCode={}", orderCodeForLog);
                return ResponseEntity.ok(response);
            }
            long orderCode = orderCodeNum.longValue();
            long amount = amountNum.longValue();

            Optional<CommissionInvoice> invoiceOpt = commissionInvoiceRepository.findByOrderCode(orderCode);
            if (invoiceOpt.isPresent()) {
                CommissionInvoice invoice = invoiceOpt.get();
                if (invoice.getStatus() != CommissionStatus.PAID) {
                    if (amount >= invoice.getCommissionAmount()) {
                        invoice.setStatus(CommissionStatus.PAID);
                        invoice.setPaidAt(LocalDateTime.now());
                        commissionInvoiceRepository.save(invoice);

                        notificationService.createNotification(
                                invoice.getOwnerId(),
                                "Thanh toán thành công",
                                String.format("Bạn đã thanh toán thành công phí duy trì hệ thống tháng %02d/%d. Cảm ơn bạn!",
                                        invoice.getMonth(), invoice.getYear()),
                                "COMMISSION_PAID",
                                invoice.getId().toString()
                        );
                        log.info("Invoice {} paid via PayOS", invoice.getId());
                    } else {
                        log.warn("Invoice {} received partial payment: {}", invoice.getId(), amount);
                    }
                }
            } else {
                log.warn("OrderCode {} not found", orderCode);
            }

            response.put("success", true);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing PayOS webhook, orderCode={}", orderCodeForLog, e);
            response.put("success", false);
            return ResponseEntity.ok(response);
        }
    }
}
