package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.Data;

@Data
public class CancelRentalRequest {
    @Size(max = 500)
    private String reason;
}
