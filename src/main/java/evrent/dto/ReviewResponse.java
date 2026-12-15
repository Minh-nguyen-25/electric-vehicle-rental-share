package evrent.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ReviewResponse {
    private UUID id;
    private UUID rentalId;
    private UUID vehicleId;
    private UUID reviewerId;
    private String reviewerName;
    private String reviewerAvatar;
    private Integer rating;
    private String comment;
    private List<String> images;
    private LocalDateTime createdAt;
}
