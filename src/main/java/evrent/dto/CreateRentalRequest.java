package evrent.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class CreateRentalRequest {
    @NotNull(message = "Vehicle ID is required")
    private UUID vehicleId;

    // Ignored for authenticated users. Backend takes userId from JWT.
    private UUID userId;

    @NotNull(message = "Start time is required")
    private LocalDateTime startTime;

    @NotNull(message = "End time is required")
    private LocalDateTime endTime;

    private String pickupLocation;
    private String returnLocation;

    // Optional. Backend calculates from vehicle rate and booking time when omitted.
    private Long totalAmount;

    // Optional. Backend defaults deposit from total amount when omitted.
    private Long depositAmount;

    private String couponCode;
    private Long discountAmount;
    private String notes;
}
