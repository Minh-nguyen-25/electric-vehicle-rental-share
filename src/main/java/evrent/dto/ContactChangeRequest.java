package evrent.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** New email and/or phone; at least one must differ from the current value. */
public record ContactChangeRequest(
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ") String phone) {
}
