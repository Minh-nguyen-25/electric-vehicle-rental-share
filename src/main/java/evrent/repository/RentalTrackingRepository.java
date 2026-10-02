package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.RentalTracking;

import java.util.List;
import java.util.UUID;

@Repository
public interface RentalTrackingRepository extends JpaRepository<RentalTracking, UUID> {
    List<RentalTracking> findByRentalIdOrderByRecordedAtDesc(UUID rentalId);
}
