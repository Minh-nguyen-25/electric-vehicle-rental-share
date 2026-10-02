package evrent.security;

import evrent.entity.Profile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class JwtService {

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    @Value("${app.jwt.secret:change-this-secret-to-a-long-random-value-before-production}")
    private String secret;

    @Value("${app.jwt.expiration-days:7}")
    private long expirationDays;

    public String generateToken(Profile profile) {
        Instant now = Instant.now();
        long issuedAt = now.getEpochSecond();
        long expiresAt = now.plusSeconds(expirationDays * 24 * 60 * 60).getEpochSecond();

        String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
        String payload = "{"
                + "\"sub\":\"" + escapeJson(profile.getId().toString()) + "\","
                + "\"email\":" + nullableJson(profile.getEmail()) + ","
                + "\"phone\":" + nullableJson(profile.getPhone()) + ","
                + "\"role\":\"" + escapeJson(profile.getRole().name()) + "\","
                + "\"iat\":" + issuedAt + ","
                + "\"exp\":" + expiresAt
                + "}";

        String encodedHeader = URL_ENCODER.encodeToString(header.getBytes(StandardCharsets.UTF_8));
        String encodedPayload = URL_ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;
        return signingInput + "." + sign(signingInput);
    }

    public UUID extractProfileId(String token) {
        String subject = extractStringClaim(readPayloadJson(token), "sub");
        return subject == null ? null : UUID.fromString(subject);
    }

    public boolean isTokenValid(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return false;
            String signingInput = parts[0] + "." + parts[1];
            if (!constantTimeEquals(sign(signingInput), parts[2])) return false;
            Long expiresAt = extractLongClaim(readPayloadJson(token), "exp");
            if (expiresAt == null) return false;
            return Instant.now().getEpochSecond() < expiresAt;
        } catch (Exception ex) {
            return false;
        }
    }

    private String readPayloadJson(String token) {
        String[] parts = token.split("\\.");
        return new String(URL_DECODER.decode(parts[1]), StandardCharsets.UTF_8);
    }

    private String sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return URL_ENCODER.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot sign JWT", ex);
        }
    }

    private boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private String nullableJson(String value) {
        return value == null ? "null" : "\"" + escapeJson(value) + "\"";
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String extractStringClaim(String json, String claim) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(claim) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    private Long extractLongClaim(String json, String claim) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(claim) + "\"\\s*:\\s*(\\d+)").matcher(json);
        return matcher.find() ? Long.parseLong(matcher.group(1)) : null;
    }
}
