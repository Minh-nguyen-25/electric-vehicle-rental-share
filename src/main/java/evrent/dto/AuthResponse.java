package evrent.dto;

import evrent.entity.Profile;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AuthResponse {
    private String token;
    private String tokenType;
    private long expiresInDays;
    private Profile profile;
}
