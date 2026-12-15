package evrent.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class CreateReviewRequest {
    @NotNull(message = "Rental ID is required")
    private UUID rentalId;

    @NotNull(message = "Vehicle ID is required")
    private UUID vehicleId;

    // Ignored for authenticated users. Backend takes userId from JWT.
    private UUID userId;

    @NotNull(message = "Rating is required")
    @Min(value = 1, message = "Rating must be at least 1")
    @Max(value = 5, message = "Rating cannot exceed 5")
    private Integer rating;

    private String comment;
    private List<String> images;
}
