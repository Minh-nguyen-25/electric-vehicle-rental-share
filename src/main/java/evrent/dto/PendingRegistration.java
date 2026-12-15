package evrent.dto;

import evrent.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Lưu tạm thông tin đăng ký trong Redis (key: register:pending:{email})
 * trong khi chờ người dùng xác thực OTP.
 * Không chứa mật khẩu gốc - chỉ chứa passwordHash đã BCrypt.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PendingRegistration {
    private String fullName;
    private String phone;
    private String email;
    private String passwordHash;
    private Role role;
    /** HMAC-SHA256 of the OTP (see OtpService#hash); the plain code is never stored. */
    private String otpHash;
}
