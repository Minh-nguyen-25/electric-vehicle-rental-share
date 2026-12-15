package evrent.integration.payos;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Computes and verifies PayOS webhook signatures (HMAC-SHA256 over the sorted
 * key=value canonical string of the "data" object).
 */
@Component
public class PayOSSignatureVerifier {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String checksumKey;

    public PayOSSignatureVerifier(@Value("${payos.checksum-key}") String checksumKey) {
        this.checksumKey = checksumKey;
    }

    public String sign(Map<String, Object> data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(checksumKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(canonicalize(data).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot compute PayOS signature", e);
        }
    }

    public boolean verify(Map<String, Object> data, String signature) {
        if (data == null || signature == null || signature.isBlank()) {
            return false;
        }
        String expected = sign(data);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    static String canonicalize(Map<String, Object> data) {
        List<String> keys = new ArrayList<>(data.keySet());
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('&');
            sb.append(k).append('=').append(stringify(data.get(k)));
        }
        return sb.toString();
    }

    private static String stringify(Object value) {
        if (value == null) return "";
        if (value instanceof Map || value instanceof Collection) {
            return MAPPER.writeValueAsString(sortDeep(value));
        }
        String s = value.toString();
        return ("null".equals(s) || "undefined".equals(s)) ? "" : s;
    }

    private static Object sortDeep(Object value) {
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> sorted = new TreeMap<>();
            m.forEach((k, v) -> sorted.put(String.valueOf(k), sortDeep(v)));
            return sorted;
        }
        if (value instanceof Collection<?> c) {
            List<Object> out = new ArrayList<>();
            c.forEach(v -> out.add(sortDeep(v)));
            return out;
        }
        return value;
    }
}
