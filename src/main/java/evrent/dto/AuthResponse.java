package evrent.dto;

import evrent.entity.Profile;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private String tokenType;
    private long expiresInDays;
    /** Access token lifetime in seconds. */
    private Long expiresIn;
    /** Rotating refresh token; exchange at POST /auth/refresh. */
    private String refreshToken;
    private evrent.dto.response.ProfileResponse profile;
    private Boolean requireLinkingVerification;
    private Boolean requireEmailInput;
    private String pendingEmail;
    private String provider;
    private String providerId;
    private String message;
}
