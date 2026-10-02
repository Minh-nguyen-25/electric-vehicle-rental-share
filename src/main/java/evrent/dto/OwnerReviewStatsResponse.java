package evrent.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class OwnerReviewStatsResponse {
    private Double averageRating;
    private Long totalReviews;
}
