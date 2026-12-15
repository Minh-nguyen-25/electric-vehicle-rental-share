package evrent.dto;

import evrent.security.RateLimitAspect;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmOAuthLinkRequest implements RateLimitAspect.LoginIdentifier {
    @NotBlank(message = "Email không được để trống.")
    private String email;

    @NotBlank(message = "Mã xác thực không được để trống.")
    private String code;

    @Override
    public String loginIdentifier() {
        return email;
    }
}
