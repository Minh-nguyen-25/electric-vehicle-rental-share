package evrent.repository;

import evrent.entity.TripLocationShare;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripLocationShareRepository extends JpaRepository<TripLocationShare, UUID> {

    Optional<TripLocationShare> findByShareToken(String shareToken);

    Optional<TripLocationShare> findByBookingId(UUID bookingId);
}
