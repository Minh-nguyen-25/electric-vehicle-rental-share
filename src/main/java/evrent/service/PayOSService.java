package evrent.service;

import evrent.exception.ExternalServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Service
@RequiredArgsConstructor
@Slf4j
public class PayOSService {

    @Value("${payos.client-id}")
    private String clientId;

    @Value("${payos.api-key}")
    private String apiKey;

    @Value("${payos.checksum-key}")
    private String checksumKey;

    @Value("${payos.checkout-url}")
    private String checkoutUrl;

    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() {
    };

    private final RestTemplate restTemplate = new RestTemplate();

    public Map<String, Object> createPaymentLink(Long orderCode, Long amount, String description, String cancelUrl, String returnUrl) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("orderCode", orderCode);
            payload.put("amount", amount.intValue());
            payload.put("description", description);
            payload.put("cancelUrl", cancelUrl);
            payload.put("returnUrl", returnUrl);

            // Create signature
            String signData = String.format("amount=%d&cancelUrl=%s&description=%s&orderCode=%d&returnUrl=%s",
                    amount.intValue(), cancelUrl, description, orderCode, returnUrl);
            
            String signature = generateHmacSHA256(signData, checksumKey);
            payload.put("signature", signature);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-client-id", clientId);
            headers.set("x-api-key", apiKey);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);
            
            log.info("Calling PayOS API to create payment link for order: {}", orderCode);
            Map<String, Object> body = restTemplate.exchange(checkoutUrl, HttpMethod.POST, request, JSON_OBJECT).getBody();
            if (body != null && "00".equals(body.get("code")) && body.get("data") instanceof Map<?, ?> data) {
                Map<String, Object> result = new HashMap<>();
                data.forEach((k, v) -> result.put(String.valueOf(k), v));
                return result;
            } else {
                log.error("PayOS Error: {}", body);
                throw new ExternalServiceException("PayOS refused to create the payment link");
            }
        } catch (ExternalServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new ExternalServiceException("PayOS call failed", e);
        }
    }

    private String generateHmacSHA256(String data, String key) throws Exception {
        Mac sha256_HMAC = Mac.getInstance("HmacSHA256");
        SecretKeySpec secret_key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256_HMAC.init(secret_key);
        byte[] bytes = sha256_HMAC.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder hash = new StringBuilder();
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hash.append('0');
            hash.append(hex);
        }
        return hash.toString();
    }
}
