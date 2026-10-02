package evrent.service;

import evrent.dto.CreateReviewRequest;
import evrent.entity.Review;

import java.util.List;
import java.util.UUID;

public interface ReviewService {
    List<Review> getReviewsByVehicleId(UUID vehicleId);
    Review createReview(CreateReviewRequest request);
    
    java.util.List<evrent.dto.ReviewResponse> getReviewsByOwnerId(UUID ownerId);
    evrent.dto.OwnerReviewStatsResponse getOwnerReviewStats(UUID ownerId);
}
