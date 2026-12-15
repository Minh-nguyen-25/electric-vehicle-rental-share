package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.dto.CreateReviewRequest;
import evrent.dto.OwnerReviewStatsResponse;
import evrent.dto.ReviewResponse;
import evrent.entity.Review;
import evrent.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping("/vehicle/{vehicleId}")
    public ResponseEntity<ApiResponse<List<Review>>> getReviewsByVehicle(@PathVariable UUID vehicleId) {
        List<Review> reviews = reviewService.getReviewsByVehicleId(vehicleId);
        return ResponseEntity.ok(ApiResponse.success(reviews));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Review>> createReview(@Valid @RequestBody CreateReviewRequest request) {
        Review created = reviewService.createReview(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Review created successfully"));
    }

    @GetMapping("/owner/{ownerId}")
    public ResponseEntity<ApiResponse<List<ReviewResponse>>> getReviewsByOwner(@PathVariable UUID ownerId) {
        List<ReviewResponse> reviews = reviewService.getReviewsByOwnerId(ownerId);
        return ResponseEntity.ok(ApiResponse.success(reviews));
    }

    @GetMapping("/owner/{ownerId}/stats")
    public ResponseEntity<ApiResponse<OwnerReviewStatsResponse>> getOwnerReviewStats(@PathVariable UUID ownerId) {
        OwnerReviewStatsResponse stats = reviewService.getOwnerReviewStats(ownerId);
        return ResponseEntity.ok(ApiResponse.success(stats));
    }
}
