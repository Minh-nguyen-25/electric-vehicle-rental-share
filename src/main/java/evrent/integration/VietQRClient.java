package evrent.integration;

import evrent.util.VietQRUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class VietQRClient {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${app.vietqr.generate-url:https://api.vietqr.io/v2/generate}")
    private String generateUrl;

    @Value("${app.vietqr.client-id:}")
    private String clientId;

    @Value("${app.vietqr.api-key:}")
    private String apiKey;

    @Value("${app.vietqr.account-no:}")
    private String accountNo;

    @Value("${app.vietqr.account-name:EVRENT}")
    private String accountName;

    @Value("${app.vietqr.acq-id:}")
    private String acqId;

    @Value("${app.vietqr.format:text}")
    private String format;

    @Value("${app.vietqr.template:compact}")
    private String template;

    public VietQRPaymentData generatePaymentQr(UUID rentalId, Long amount, String transferContent) {
        return generatePaymentQr(rentalId, amount, transferContent, accountNo, accountName, acqId);
    }

    public VietQRPaymentData generatePaymentQr(UUID rentalId, Long amount, String transferContent, String targetAccountNo, String targetAccountName, String targetAcqId) {
        if (!hasText(targetAccountNo) || !hasText(targetAcqId)) {
            return new VietQRPaymentData(VietQRUtils.generateVietQRPayload(rentalId, amount), null);
        }

        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("accountNo", targetAccountNo.trim());
            body.put("accountName", targetAccountName != null ? targetAccountName.trim() : "");
            
            // Map short name to BIN if necessary, otherwise use raw
            String bin = getBinCode(targetAcqId.trim());
            body.put("acqId", Integer.parseInt(bin));
            
            body.put("amount", amount != null ? amount : 0L);
            body.put("addInfo", normalizeTransferContent(transferContent));
            body.put("format", format);
            body.put("template", template);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(generateUrl))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", clientId.trim())
                    .header("x-api-key", apiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("VietQR API returned HTTP " + response.statusCode());
            }

            JsonNode root = objectMapper.readTree(response.body());
            if (!"00".equals(root.path("code").asString())) {
                throw new IllegalStateException("VietQR API error: " + root.path("desc").asString("unknown error"));
            }

            JsonNode data = root.path("data");
            String qrCode = data.path("qrCode").asString(null);
            if (qrCode == null || qrCode.isBlank()) {
                throw new IllegalStateException("VietQR API response does not contain qrCode");
            }
            return new VietQRPaymentData(qrCode, data.path("qrDataURL").asString(null));
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot call VietQR API", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("VietQR API call was interrupted", ex);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Bank acq-id/BIN must be numeric: " + targetAcqId, ex);
        }
    }

    private String getBinCode(String bankCode) {
        return switch (bankCode.toUpperCase()) {
            case "MB" -> "970422";
            case "VCB" -> "970436";
            case "TCB" -> "970407";
            case "VTB" -> "970415";
            case "BIDV" -> "970418";
            case "ACB" -> "970416";
            case "VPB" -> "970432";
            case "TPB" -> "970423";
            case "STB" -> "970403";
            case "VIB" -> "970441";
            default -> bankCode; // Assumes it is already a numeric BIN if not matching short codes
        };
    }

    private boolean isConfigured() {
        return hasText(clientId) && hasText(apiKey) && hasText(accountNo) && hasText(acqId);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String normalizeTransferContent(String transferContent) {
        String normalized = (transferContent == null ? "" : transferContent)
                .replaceAll("[^A-Za-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.length() > 25) {
            return normalized.substring(0, 25);
        }
        return normalized;
    }

    public record VietQRPaymentData(String qrCode, String qrDataUrl) {
    }
}
