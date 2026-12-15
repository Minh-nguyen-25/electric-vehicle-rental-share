package evrent.service.impl;

import evrent.dto.TripReviewDTO;
import evrent.entity.Profile;
import evrent.entity.TripBooking;
import evrent.entity.TripPost;
import evrent.entity.TripReview;
import evrent.enums.TripBookingStatus;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.TripBookingRepository;
import evrent.repository.TripPostRepository;
import evrent.repository.TripReviewRepository;
import evrent.security.SecurityUtils;
import evrent.service.TripReviewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class TripReviewServiceImpl implements TripReviewService {

    private final TripReviewRepository reviewRepository;
    private final TripBookingRepository bookingRepository;
    private final TripPostRepository postRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public TripReviewDTO createReview(TripReviewDTO request) {
        UUID reviewerId = securityUtils.currentProfileId();
        TripBooking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Booking"));

        if (booking.getStatus() != TripBookingStatus.COMPLETED) {
            throw new BadRequestException("Chỉ được đánh giá khi chuyến đi đã hoàn thành");
        }

        if (reviewRepository.existsByBookingIdAndReviewerId(booking.getId(), reviewerId)) {
            throw new BadRequestException("Bạn đã đánh giá chuyến đi này rồi");
        }

        TripPost post = postRepository.findById(booking.getPostId()).orElseThrow();
        UUID revieweeId;
        if (reviewerId.equals(booking.getPassengerId())) {
            revieweeId = post.getAuthorId();
        } else if (reviewerId.equals(post.getAuthorId())) {
            revieweeId = booking.getPassengerId();
        } else {
            throw new BadRequestException("Bạn không phải là thành viên của chuyến đi này");
        }

        String tagsJson = "[]";
        try {
            if (request.getTags() != null) {
                tagsJson = objectMapper.writeValueAsString(request.getTags());
            }
        } catch (Exception e) {
            log.error("Lỗi parse tags", e);
        }

        TripReview review = TripReview.builder()
                .bookingId(booking.getId())
                .reviewerId(reviewerId)
                .revieweeId(revieweeId)
                .rating(request.getRating())
                .tags(tagsJson)
                .comment(request.getComment())
                .build();
        
        review = reviewRepository.save(review);
        return mapToDTO(review);
    }

    @Override
    public List<TripReviewDTO> getUserReviews(UUID userId) {
        return reviewRepository.findByRevieweeIdOrderByCreatedAtDesc(userId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public Double getUserAverageRating(UUID userId) {
        Double avg = reviewRepository.getAverageRating(userId);
        return avg != null ? avg : 0.0;
    }

    private TripReviewDTO mapToDTO(TripReview review) {
        Profile reviewer = review.getReviewer() != null ? review.getReviewer() : profileRepository.findById(review.getReviewerId()).orElse(null);
        List<String> tags = new ArrayList<>();
        try {
            if (review.getTags() != null) {
                tags = objectMapper.readValue(review.getTags(), new TypeReference<List<String>>() {});
            }
        } catch (Exception e) {
            log.error("Lỗi parse tags", e);
        }
        return TripReviewDTO.builder()
                .id(review.getId())
                .bookingId(review.getBookingId())
                .reviewerId(review.getReviewerId())
                .reviewerName(reviewer != null ? reviewer.getFullName() : "Unknown")
                .reviewerAvatar(reviewer != null ? reviewer.getAvatarUrl() : null)
                .revieweeId(review.getRevieweeId())
                .rating(review.getRating())
                .tags(tags)
                .comment(review.getComment())
                .createdAt(review.getCreatedAt())
                .build();
    }
}
