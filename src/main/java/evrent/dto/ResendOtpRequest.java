package evrent.dto;

import evrent.security.RateLimitAspect;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ResendOtpRequest implements RateLimitAspect.LoginIdentifier {
    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    private String email;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
