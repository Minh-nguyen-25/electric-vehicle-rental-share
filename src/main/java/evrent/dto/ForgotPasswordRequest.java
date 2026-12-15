package evrent.dto;

import evrent.security.RateLimitAspect;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ForgotPasswordRequest implements RateLimitAspect.LoginIdentifier {
    @NotBlank
    @Email
    private String email;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
