package evrent.dto;

import evrent.enums.Role;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class OAuthLoginRequest {
    @NotBlank
    private String provider; // "google" or "facebook"

    private String accessToken;
    private String idToken;
    private String providerId;
    private String email;
    private String fullName;
    private String avatarUrl;
    private Role role;
}
