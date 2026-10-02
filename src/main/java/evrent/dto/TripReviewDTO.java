package evrent.dto;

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
    private UUID bookingId;
    private UUID reviewerId;
    private String reviewerName;
    private String reviewerAvatar;
    private UUID revieweeId;
    private Integer rating;
    private List<String> tags;
    private String comment;
    private LocalDateTime createdAt;
}
