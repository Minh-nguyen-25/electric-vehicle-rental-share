package evrent.service;

import evrent.dto.TripReviewDTO;

import java.util.List;
import java.util.UUID;

public interface TripReviewService {
    TripReviewDTO createReview(TripReviewDTO request);
    List<TripReviewDTO> getUserReviews(UUID userId);
    Double getUserAverageRating(UUID userId);
}
