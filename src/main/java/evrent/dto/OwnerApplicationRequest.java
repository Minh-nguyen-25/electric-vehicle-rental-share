package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OwnerApplicationRequest(
        @NotBlank @Size(max = 255) String companyName,
        @NotBlank @Pattern(regexp = "^[0-9]{10}(-[0-9]{3})?$", message = "Mã số thuế gồm 10 số (hoặc 10 số-3 số)") String taxCode,
        @NotBlank @Size(max = 100) String bankName,
        @NotBlank @Pattern(regexp = "^[0-9]{6,20}$", message = "Số tài khoản gồm 6-20 chữ số") String bankAccountNumber,
        @NotBlank @Size(max = 255) String bankAccountOwner,
        @Size(max = 1000) String note) {
}
