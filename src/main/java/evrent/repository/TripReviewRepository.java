package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import evrent.entity.TripReview;

import java.util.List;
import java.util.UUID;

@Repository
public interface TripReviewRepository extends JpaRepository<TripReview, UUID> {

    List<TripReview> findByRevieweeIdOrderByCreatedAtDesc(UUID revieweeId);

    List<TripReview> findByBookingId(UUID bookingId);

    boolean existsByBookingIdAndReviewerId(UUID bookingId, UUID reviewerId);

    @Query("SELECT AVG(r.rating) FROM TripReview r WHERE r.revieweeId = :userId")
    Double getAverageRating(@Param("userId") UUID userId);

    long countByRevieweeId(UUID revieweeId);
}
