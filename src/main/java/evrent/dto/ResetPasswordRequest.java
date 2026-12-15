package evrent.dto;

import evrent.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ResetPasswordRequest {
    @NotBlank(message = "Mã đặt lại mật khẩu không được để trống.")
    private String token;

    @NotBlank(message = "Mật khẩu mới không được để trống.")
    @StrongPassword
    private String newPassword;
}
