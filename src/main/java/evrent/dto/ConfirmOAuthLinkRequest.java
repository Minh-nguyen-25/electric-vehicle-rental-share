package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmOAuthLinkRequest {
    @NotBlank(message = "Email không được để trống.")
    private String email;

    @NotBlank(message = "Mã xác thực không được để trống.")
    private String code;
}
