package evrent.service.impl;

import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;
import evrent.exception.BadRequestException;
import evrent.service.OAuthProviderService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OAuthProviderServiceImpl implements OAuthProviderService {

    private static final Set<String> VALID_GOOGLE_ISSUERS = Set.of(
            "accounts.google.com",
            "https://accounts.google.com"
    );

    private final RestClient restClient = RestClient.create();
    private final ObjectMapper objectMapper;

    @Value("${app.oauth.google.client-id:}")
    private String googleClientId;

    @Value("${app.oauth.facebook.app-id:}")
    private String facebookAppId;

    @Value("${app.oauth.facebook.app-secret:}")
    private String facebookAppSecret;

    @Override
    public OAuthUserInfo loadUserInfo(String provider, OAuthLoginRequest request) {
        try {
            return switch (provider) {
                case "GOOGLE" -> loadGoogleUserInfo(request);
                case "FACEBOOK" -> loadFacebookUserInfo(request);
                default -> throw new BadRequestException("Nhà cung cấp OAuth không hợp lệ. Chỉ hỗ trợ Google hoặc Facebook.");
            };
        } catch (RestClientException ex) {
            throw new BadRequestException("Mã xác thực OAuth không hợp lệ hoặc đã hết hạn. Vui lòng thử lại.");
        }
    }

    private OAuthUserInfo loadGoogleUserInfo(OAuthLoginRequest request) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new BadRequestException("Cấu hình Google OAuth chưa sẵn sàng trên máy chủ.");
        }

        String body;
        String expectedSubFromTokenInfo = null;
        if (request.getIdToken() != null && !request.getIdToken().isBlank()) {
            body = restClient.get()
                    .uri(URI.create("https://oauth2.googleapis.com/tokeninfo?id_token=" + encode(request.getIdToken())))
                    .retrieve()
                    .body(String.class);
            JsonNode tokenRoot = parseJson(body, "Google");
            verifyGoogleAudienceAndClaims(tokenRoot);
            return buildGoogleUserInfo(tokenRoot, null);
        } else if (request.getAccessToken() != null && !request.getAccessToken().isBlank()) {
            String tokenInfoBody = restClient.get()
                    .uri(URI.create("https://oauth2.googleapis.com/tokeninfo?access_token=" + encode(request.getAccessToken())))
                    .retrieve()
                    .body(String.class);
            JsonNode tokenInfoRoot = parseJson(tokenInfoBody, "Google");
            verifyGoogleAudienceAndClaims(tokenInfoRoot);
            expectedSubFromTokenInfo = textOrNull(tokenInfoRoot, "sub");

            body = restClient.get()
                    .uri(URI.create("https://www.googleapis.com/oauth2/v3/userinfo"))
                    .header("Authorization", "Bearer " + request.getAccessToken())
                    .retrieve()
                    .body(String.class);
            JsonNode userInfoRoot = parseJson(body, "Google");
            return buildGoogleUserInfo(userInfoRoot, expectedSubFromTokenInfo);
        } else {
            throw new BadRequestException("Thiếu token xác thực Google (idToken hoặc accessToken).");
        }
    }

    private void verifyGoogleAudienceAndClaims(JsonNode root) {
        String aud = textOrNull(root, "aud");
        String azp = textOrNull(root, "azp");
        String expectedClientId = googleClientId.trim();

        boolean audienceMatched = expectedClientId.equals(aud) || expectedClientId.equals(azp);
        if (!audienceMatched) {
            throw new BadRequestException("Token Google không thuộc về ứng dụng này (audience mismatch).");
        }

        String iss = textOrNull(root, "iss");
        if (iss != null && !VALID_GOOGLE_ISSUERS.contains(iss)) {
            throw new BadRequestException("Issuer của token Google không hợp lệ.");
        }

        if (root.hasNonNull("exp")) {
            long exp = root.get("exp").asLong(0L);
            if (exp <= Instant.now().getEpochSecond()) {
                throw new BadRequestException("Token Google đã hết hạn.");
            }
        }
    }

    private OAuthUserInfo buildGoogleUserInfo(JsonNode root, String expectedSub) {
        String sub = textOrNull(root, "sub");
        String email = textOrNull(root, "email");
        String name = textOrNull(root, "name");
        String picture = textOrNull(root, "picture");

        boolean emailVerified = false;
        if (root.hasNonNull("email_verified")) {
            JsonNode ev = root.get("email_verified");
            if (ev.isBoolean()) {
                emailVerified = ev.asBoolean();
            } else if (ev.isString()) {
                emailVerified = Boolean.parseBoolean(ev.asString());
            }
        }

        if (sub == null || sub.isBlank()) {
            throw new BadRequestException("Không thể xác định danh tính tài khoản Google (thiếu ID).");
        }
        if (expectedSub != null && !expectedSub.isBlank() && !expectedSub.equals(sub)) {
            throw new BadRequestException("Thông tin tài khoản Google không khớp với token xác thực.");
        }

        return OAuthUserInfo.builder()
                .providerId(sub)
                .email(email)
                .fullName(name)
                .avatarUrl(picture)
                .emailVerified(emailVerified)
                .build();
    }

    private OAuthUserInfo loadFacebookUserInfo(OAuthLoginRequest request) {
        if (facebookAppId == null || facebookAppId.isBlank()
                || facebookAppSecret == null || facebookAppSecret.isBlank()) {
            throw new BadRequestException("Cấu hình Facebook OAuth chưa sẵn sàng trên máy chủ.");
        }

        String token = request.getAccessToken();
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Thiếu mã truy cập Facebook. Vui lòng thử lại.");
        }

        String appAccessToken = facebookAppId.trim() + "|" + facebookAppSecret.trim();
        String debugBody = restClient.get()
                .uri(URI.create("https://graph.facebook.com/debug_token?input_token=" + encode(token)
                        + "&access_token=" + encode(appAccessToken)))
                .retrieve()
                .body(String.class);

        JsonNode debugRoot = parseJson(debugBody, "Facebook");
        JsonNode debugData = debugRoot.path("data");
        boolean isValid = debugData.path("is_valid").asBoolean(false);
        String tokenAppId = textOrNull(debugData, "app_id");
        String debugUserId = textOrNull(debugData, "user_id");

        if (!isValid || !facebookAppId.trim().equals(tokenAppId) || debugUserId == null || debugUserId.isBlank()) {
            throw new BadRequestException("Token Facebook không hợp lệ hoặc không thuộc về ứng dụng này.");
        }

        String body = restClient.get()
                .uri(URI.create("https://graph.facebook.com/me?fields=id,name,email,picture.type(large)&access_token=" + encode(token)))
                .retrieve()
                .body(String.class);

        JsonNode root = parseJson(body, "Facebook");
        String id = textOrNull(root, "id");
        String email = textOrNull(root, "email");
        String name = textOrNull(root, "name");
        String avatarUrl = null;
        if (root.hasNonNull("picture") && root.get("picture").hasNonNull("data") && root.get("picture").get("data").hasNonNull("url")) {
            avatarUrl = root.get("picture").get("data").get("url").asString();
        }

        if (id == null || id.isBlank() || !debugUserId.equals(id)) {
            throw new BadRequestException("Không thể xác định danh tính tài khoản Facebook.");
        }

        // Facebook không đảm bảo tính xác thực của email như OIDC -> emailVerified = false
        return OAuthUserInfo.builder()
                .providerId(id)
                .email(email)
                .fullName(name)
                .avatarUrl(avatarUrl)
                .emailVerified(false)
                .build();
    }

    private JsonNode parseJson(String body, String providerName) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích dữ liệu " + providerName + ".");
        }
    }

    private String textOrNull(JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asString() : null;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
