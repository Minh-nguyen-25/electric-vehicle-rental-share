package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.TripBooking;
import evrent.enums.TripBookingStatus;

import java.util.List;
import java.util.UUID;

@Repository
public interface TripBookingRepository extends JpaRepository<TripBooking, UUID> {

    List<TripBooking> findByPostId(UUID postId);

    List<TripBooking> findByPassengerId(UUID passengerId);

    List<TripBooking> findByPostIdAndStatus(UUID postId, TripBookingStatus status);

    List<TripBooking> findByPassengerIdAndStatus(UUID passengerId, TripBookingStatus status);

    long countByPostIdAndStatusIn(UUID postId, List<TripBookingStatus> statuses);
}
