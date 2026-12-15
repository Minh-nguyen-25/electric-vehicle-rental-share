package evrent.controller;

import evrent.integration.payos.PayOSSignatureVerifier;
import evrent.observability.AppMetrics;
import evrent.service.CommissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final CommissionService commissionService;
    private final PayOSSignatureVerifier signatureVerifier;
    private final AppMetrics metrics;

    @PostMapping("/payos")
    public ResponseEntity<Map<String, Object>> handlePayOSWebhook(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);

        Object orderCodeForLog = null;
        try {
            if (!(payload.get("data") instanceof Map<?, ?> rawData)) {
                log.warn("PayOS webhook rejected: missing data");
                metrics.webhook("rejected_payload");
                return ResponseEntity.ok(response);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) rawData;
            orderCodeForLog = data.get("orderCode");

            Object signature = payload.get("signature");
            if (!(signature instanceof String receivedSignature)
                    || !signatureVerifier.verify(data, receivedSignature)) {
                log.warn("PayOS webhook rejected: invalid or missing signature, orderCode={}", orderCodeForLog);
                metrics.webhook("rejected_signature");
                return ResponseEntity.ok(response);
            }

            if (!"00".equals(payload.get("code"))) {
                metrics.webhook("ignored");
                return ResponseEntity.ok(response);
            }

            if (!(data.get("orderCode") instanceof Number orderCodeNum)
                    || !(data.get("amount") instanceof Number amountNum)) {
                log.warn("PayOS webhook rejected: missing orderCode or amount, orderCode={}", orderCodeForLog);
                metrics.webhook("rejected_payload");
                return ResponseEntity.ok(response);
            }
            long orderCode = orderCodeNum.longValue();
            long amount = amountNum.longValue();

            commissionService.settleFromWebhook(orderCode, amount);
            metrics.webhook("settled");

            response.put("success", true);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing PayOS webhook, orderCode={}", orderCodeForLog, e);
            metrics.webhook("error");
            response.put("success", false);
            return ResponseEntity.ok(response);
        }
    }
}
