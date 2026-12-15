package evrent.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterWithPhoneRequest implements evrent.security.RateLimitAspect.LoginIdentifier {
    @NotBlank
    private String fullName;

    @NotBlank
    private String phone;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @evrent.validation.StrongPassword
    private String password;

    private evrent.enums.Role role;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
