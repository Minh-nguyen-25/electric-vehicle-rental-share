package evrent.service.impl;

import evrent.dto.CreateReviewRequest;
import evrent.dto.OwnerReviewStatsResponse;
import evrent.dto.ReviewResponse;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Review;
import evrent.enums.RentalStatus;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.RentalRepository;
import evrent.repository.ReviewRepository;
import evrent.security.SecurityUtils;
import evrent.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviewRepository;
    private final RentalRepository rentalRepository;
    private final SecurityUtils securityUtils;
    private final ProfileRepository profileRepository;

    @Override
    @Transactional(readOnly = true)
    public List<Review> getReviewsByVehicleId(UUID vehicleId) {
        return reviewRepository.findByVehicleId(vehicleId);
    }

    @Override
    public Review createReview(CreateReviewRequest request) {
        securityUtils.requireUserOrAdmin();
        Rental rental = rentalRepository.findById(request.getRentalId())
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + request.getRentalId()));
        if (!securityUtils.isAdmin() && !rental.getUserId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền đánh giá đơn thuê này.");
        }
        if (rental.getStatus() != RentalStatus.COMPLETED) {
            throw new BadRequestException("Chỉ đánh giá được sau khi đã trả xe.");
        }
        if (!rental.getVehicleId().equals(request.getVehicleId())) {
            throw new BadRequestException("Xe đánh giá không khớp với xe trong đơn thuê.");
        }

        if (reviewRepository.findByRentalId(request.getRentalId()).isPresent()) {
            throw new BadRequestException("Bạn đã đánh giá chuyến đi này rồi.");
        }

        UUID userId = securityUtils.isAdmin() && request.getUserId() != null
                ? request.getUserId()
                : securityUtils.currentProfileId();

        Review review = Review.builder()
                .rentalId(request.getRentalId())
                .userId(userId)
                .vehicleId(rental.getVehicleId())
                .ownerId(rental.getOwnerId())
                .rating(request.getRating())
                .comment(request.getComment())
                .images(request.getImages() != null ? request.getImages() : new ArrayList<>())
                .build();

        return reviewRepository.save(review);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewResponse> getReviewsByOwnerId(UUID ownerId) {
        List<Review> reviews = reviewRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId);
        return reviews.stream().map(review -> {
            Profile reviewer = profileRepository.findById(review.getUserId()).orElse(null);
            return ReviewResponse.builder()
                    .id(review.getId())
                    .rentalId(review.getRentalId())
                    .vehicleId(review.getVehicleId())
                    .reviewerId(review.getUserId())
                    .reviewerName(reviewer != null ? reviewer.getFullName() : "Khách hàng ẩn danh")
                    .reviewerAvatar(reviewer != null ? reviewer.getAvatarUrl() : null)
                    .rating(review.getRating())
                    .comment(review.getComment())
                    .images(review.getImages())
                    .createdAt(review.getCreatedAt())
                    .build();
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public OwnerReviewStatsResponse getOwnerReviewStats(UUID ownerId) {
        Double avg = reviewRepository.getAverageRatingByOwnerId(ownerId);
        Long count = (long) reviewRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId).size();
        
        return OwnerReviewStatsResponse.builder()
                .averageRating(avg != null ? Math.round(avg * 10.0) / 10.0 : 0.0)
                .totalReviews(count)
                .build();
    }
}
