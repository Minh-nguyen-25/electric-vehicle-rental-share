package evrent.repository;

import evrent.entity.TripLocationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripLocationLogRepository extends JpaRepository<TripLocationLog, UUID> {

    // Lấy vị trí mới nhất của user trong 1 booking
    Optional<TripLocationLog> findFirstByBookingIdAndUserIdOrderByRecordedAtDesc(
            UUID bookingId, UUID userId);

    // Lấy toàn bộ lịch sử vị trí cho 1 booking
    List<TripLocationLog> findByBookingIdOrderByRecordedAtAsc(UUID bookingId);

    // Lấy vị trí mới nhất của tất cả user trong 1 booking
    @Query("SELECT l FROM TripLocationLog l WHERE l.bookingId = :bookingId " +
           "AND l.recordedAt = (SELECT MAX(l2.recordedAt) FROM TripLocationLog l2 " +
           "WHERE l2.bookingId = l.bookingId AND l2.userId = l.userId)")
    List<TripLocationLog> findLatestByBookingId(@Param("bookingId") UUID bookingId);
}
