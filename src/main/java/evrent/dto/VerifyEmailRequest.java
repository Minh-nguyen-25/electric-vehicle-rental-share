package evrent.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class VerifyEmailRequest implements evrent.security.RateLimitAspect.LoginIdentifier {
    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Pattern(regexp = "\\d{6}", message = "Verification code must contain exactly 6 digits")
    private String code;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
