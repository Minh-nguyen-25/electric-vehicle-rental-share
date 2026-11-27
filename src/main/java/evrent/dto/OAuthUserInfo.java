package evrent.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class OAuthUserInfo {
    private String providerId;
    private String email;
    private String fullName;
    private String avatarUrl;
    private Boolean emailVerified;
}
