package evrent.dto;

import evrent.enums.Role;
import evrent.security.RateLimitAspect;
import evrent.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RegisterWithPhoneRequest implements RateLimitAspect.LoginIdentifier {
    @NotBlank
    private String fullName;

    @NotBlank
    private String phone;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @StrongPassword
    private String password;

    private Role role;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
