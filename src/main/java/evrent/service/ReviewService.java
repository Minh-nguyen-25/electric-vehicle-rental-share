package evrent.service;

import evrent.dto.CreateReviewRequest;
import evrent.dto.OwnerReviewStatsResponse;
import evrent.dto.ReviewResponse;
import evrent.entity.Review;

import java.util.List;
import java.util.UUID;

public interface ReviewService {
    List<Review> getReviewsByVehicleId(UUID vehicleId);
    Review createReview(CreateReviewRequest request);
    
    List<ReviewResponse> getReviewsByOwnerId(UUID ownerId);
    OwnerReviewStatsResponse getOwnerReviewStats(UUID ownerId);
}
