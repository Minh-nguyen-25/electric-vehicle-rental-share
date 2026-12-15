package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripReviewDTO {
    private UUID id;
    @NotNull
    private UUID bookingId;
    private UUID reviewerId;
    private String reviewerName;
    private String reviewerAvatar;
    private UUID revieweeId;
    @NotNull @Min(1) @Max(5)
    private Integer rating;
    @Size(max = 10)
    private List<@Size(max = 50) String> tags;
    @Size(max = 2000)
    private String comment;
    private LocalDateTime createdAt;
}
