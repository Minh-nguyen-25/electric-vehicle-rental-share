package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmPaymentRequest(@NotBlank @Size(max = 64) String orderCode) {
}
