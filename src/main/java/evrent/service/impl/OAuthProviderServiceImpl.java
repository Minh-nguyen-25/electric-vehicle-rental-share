package evrent.service.impl;

import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;
import evrent.exception.BadRequestException;
import evrent.service.OAuthProviderService;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class OAuthProviderServiceImpl implements OAuthProviderService {

    private final RestClient restClient = RestClient.create();

    @Override
    public OAuthUserInfo loadUserInfo(String provider, OAuthLoginRequest request) {
        try {
            return switch (provider) {
                case "GOOGLE" -> loadGoogleUserInfo(request);
                case "FACEBOOK" -> loadFacebookUserInfo(request);
                default -> throw new BadRequestException("Nhà cung cấp OAuth không hợp lệ. Chỉ hỗ trợ Google hoặc Facebook.");
            };
        } catch (RestClientException ex) {
            ex.printStackTrace();
            throw new BadRequestException("Mã xác thực OAuth không hợp lệ. Vui lòng thử lại.");
        }
    }

    private OAuthUserInfo loadGoogleUserInfo(OAuthLoginRequest request) {
        String body;
        if (request.getIdToken() != null && !request.getIdToken().isBlank()) {
            body = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token=" + encode(request.getIdToken()))
                    .retrieve()
                    .body(String.class);
        } else {
            body = restClient.get()
                    .uri("https://www.googleapis.com/oauth2/v3/userinfo")
                    .header("Authorization", "Bearer " + request.getAccessToken())
                    .retrieve()
                    .body(String.class);
        }

        return OAuthUserInfo.builder()
                .providerId(firstNonBlank(jsonString(body, "sub"), request.getProviderId()))
                .email(firstNonBlank(jsonString(body, "email"), request.getEmail()))
                .fullName(firstNonBlank(jsonString(body, "name"), request.getFullName()))
                .avatarUrl(firstNonBlank(jsonString(body, "picture"), request.getAvatarUrl()))
                .build();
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
            tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();
            tools.jackson.databind.JsonNode root = mapper.readTree(body);
            String id = root.hasNonNull("id") ? root.get("id").asText() : null;
            String email = root.hasNonNull("email") ? root.get("email").asText() : null;
            if (email == null && id != null) {
                email = id + "@facebook.local";
            }
            String name = root.hasNonNull("name") ? root.get("name").asText() : null;
            String avatarUrl = null;
            if (root.hasNonNull("picture") && root.get("picture").hasNonNull("data") && root.get("picture").get("data").hasNonNull("url")) {
                avatarUrl = root.get("picture").get("data").get("url").asText();
            }

            return OAuthUserInfo.builder()
                    .providerId(firstNonBlank(id, request.getProviderId()))
                    .email(firstNonBlank(email, request.getEmail()))
                    .fullName(firstNonBlank(name, request.getFullName()))
                    .avatarUrl(firstNonBlank(avatarUrl, request.getAvatarUrl()))
                    .build();
        } catch (Exception e) {
            throw new BadRequestException("Lỗi phân tích dữ liệu Facebook: " + e.getMessage());
        }
    }

    private String jsonString(String json, String field) {
        if (json == null) return null;
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"").matcher(json);
        if (!matcher.find()) return null;
        return unescapeJson(matcher.group(1));
    }

    private String firstNonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : fallback;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String unescapeJson(String value) {
        return value.replace("\\/", "/")
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
                    .replace("\\u0040", "@");
    }
}
