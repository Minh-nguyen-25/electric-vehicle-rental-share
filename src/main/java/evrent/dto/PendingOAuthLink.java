package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingOAuthLink implements Serializable {
    private UUID profileId;
    private String email;
    private String provider;
    private String providerId;
    private String fullName;
    private String avatarUrl;
    /** HMAC-SHA256 of the OTP (see OtpService#hash); the plain code is never stored. */
    private String otpHash;
    private Boolean isNewProfile;
}
