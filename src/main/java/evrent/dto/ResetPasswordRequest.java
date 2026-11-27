package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ResetPasswordRequest {
    @NotBlank(message = "Mã đặt lại mật khẩu không được để trống.")
    private String token;

    @NotBlank(message = "Mật khẩu mới không được để trống.")
    @Size(min = 8, max = 72, message = "Mật khẩu phải từ 8 đến 72 ký tự.")
    private String newPassword;
}
