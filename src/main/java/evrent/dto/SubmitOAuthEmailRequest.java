package evrent.dto;

import evrent.security.RateLimitAspect;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubmitOAuthEmailRequest implements RateLimitAspect.LoginIdentifier {
    @NotBlank(message = "Nhà cung cấp không được để trống.")
    private String provider;

    @NotBlank(message = "Provider ID không được để trống.")
    private String providerId;

    @NotBlank(message = "Email không được để trống.")
    @Email(message = "Địa chỉ email không đúng định dạng.")
    private String email;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
