package evrent.service.impl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;
import evrent.exception.BadRequestException;
import evrent.service.OAuthProviderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class OAuthProviderServiceImpl implements OAuthProviderService {

    private final RestClient restClient = RestClient.create();
    private final ObjectMapper objectMapper;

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
        String body;
        if (request.getIdToken() != null && !request.getIdToken().isBlank()) {
            body = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token=" + encode(request.getIdToken()))
                    .retrieve()
                    .body(String.class);
        } else if (request.getAccessToken() != null && !request.getAccessToken().isBlank()) {
            body = restClient.get()
                    .uri("https://www.googleapis.com/oauth2/v3/userinfo")
                    .header("Authorization", "Bearer " + request.getAccessToken())
                    .retrieve()
                    .body(String.class);
        } else {
            throw new BadRequestException("Thiếu token xác thực Google (idToken hoặc accessToken).");
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            String sub = root.hasNonNull("sub") ? root.get("sub").asText() : null;
            String email = root.hasNonNull("email") ? root.get("email").asText() : null;
            String name = root.hasNonNull("name") ? root.get("name").asText() : null;
            String picture = root.hasNonNull("picture") ? root.get("picture").asText() : null;

            boolean emailVerified = false;
            if (root.hasNonNull("email_verified")) {
                JsonNode ev = root.get("email_verified");
                if (ev.isBoolean()) {
                    emailVerified = ev.asBoolean();
                } else if (ev.isTextual()) {
                    emailVerified = Boolean.parseBoolean(ev.asText());
                }
            }

            if (sub == null || sub.isBlank()) {
                throw new BadRequestException("Không thể xác định danh tính tài khoản Google (thiếu ID).");
            }

            return OAuthUserInfo.builder()
                    .providerId(sub)
                    .email(email)
                    .fullName(name)
                    .avatarUrl(picture)
                    .emailVerified(emailVerified)
                    .build();
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích dữ liệu Google: " + e.getMessage());
        }
    }

    private OAuthUserInfo loadFacebookUserInfo(OAuthLoginRequest request) {
        String token = request.getAccessToken();
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Thiếu mã truy cập Facebook. Vui lòng thử lại.");
        }

        String body = restClient.get()
                .uri("https://graph.facebook.com/me?fields=id,name,email,picture.type(large)&access_token=" + encode(token))
                .retrieve()
                .body(String.class);

        try {
            JsonNode root = objectMapper.readTree(body);
            String id = root.hasNonNull("id") ? root.get("id").asText() : null;
            String email = root.hasNonNull("email") ? root.get("email").asText() : null;
            String name = root.hasNonNull("name") ? root.get("name").asText() : null;
            String avatarUrl = null;
            if (root.hasNonNull("picture") && root.get("picture").hasNonNull("data") && root.get("picture").get("data").hasNonNull("url")) {
                avatarUrl = root.get("picture").get("data").get("url").asText();
            }

            if (id == null || id.isBlank()) {
                throw new BadRequestException("Không thể xác định danh tính tài khoản Facebook (thiếu ID).");
            }

            // Facebook không đảm bảo tính xác thực của email như OIDC -> emailVerified = false
            return OAuthUserInfo.builder()
                    .providerId(id)
                    .email(email)
                    .fullName(name)
                    .avatarUrl(avatarUrl)
                    .emailVerified(false)
                    .build();
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích dữ liệu Facebook: " + e.getMessage());
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
