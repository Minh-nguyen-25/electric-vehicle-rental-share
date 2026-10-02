package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.Review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReviewRepository extends JpaRepository<Review, UUID> {
    List<Review> findByVehicleId(UUID vehicleId);
    Optional<Review> findByRentalId(UUID rentalId);
    List<Review> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);
    
    @org.springframework.data.jpa.repository.Query("SELECT AVG(r.rating) FROM Review r WHERE r.ownerId = :ownerId")
    Double getAverageRatingByOwnerId(@org.springframework.data.repository.query.Param("ownerId") UUID ownerId);
}
