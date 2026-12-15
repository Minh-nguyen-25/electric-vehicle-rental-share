package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.Data;

@Data
public class ApproveRentalRequest {
    @Size(max = 500)
    private String pickupLocation;
    @Size(max = 500)
    private String returnLocation;
    @Size(max = 1000)
    private String notes;
}
