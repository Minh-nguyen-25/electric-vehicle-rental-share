package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest implements evrent.security.RateLimitAspect.LoginIdentifier {
    @NotBlank
    private String username;

    @NotBlank
    private String password;

    @Override
    public String loginIdentifier() {
        return username;
    }
}
