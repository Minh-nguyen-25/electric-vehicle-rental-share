package evrent.security;

import evrent.dto.AuthResponse;
import evrent.dto.response.ProfileResponse;
import evrent.entity.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Issues an access token plus a new refresh token session for a signed-in profile. */
@Component
@RequiredArgsConstructor
public class AuthTokenIssuer {

    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthResponse issue(Profile profile) {
        return AuthResponse.builder()
                .token(jwtService.generateToken(profile))
                .refreshToken(refreshTokenService.issue(profile))
                .expiresIn(jwtService.accessTokenTtl().toSeconds())
                .tokenType("Bearer")
                .expiresInDays(refreshTokenService.refreshTokenTtl().toDays())
                .profile(ProfileResponse.from(profile))
                .build();
    }
}
