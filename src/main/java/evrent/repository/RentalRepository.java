package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.Rental;
import evrent.enums.RentalStatus;

import java.util.List;
import java.util.UUID;

@Repository
public interface RentalRepository extends JpaRepository<Rental, UUID> {
    List<Rental> findByUserId(UUID userId);
    List<Rental> findByOwnerId(UUID ownerId);
    List<Rental> findByVehicleId(UUID vehicleId);
    boolean existsByVehicleIdAndStatusAndIdNot(UUID vehicleId, RentalStatus status, UUID id);
    boolean existsByVehicleIdAndUserIdAndStatus(UUID vehicleId, UUID userId, RentalStatus status);
    List<Rental> findByStatus(RentalStatus status);
    List<Rental> findByVehicleIdInAndStatus(java.util.Collection<UUID> vehicleIds, RentalStatus status);
    List<Rental> findByOwnerIdAndStatus(UUID ownerId, RentalStatus status);
    List<Rental> findByVehicleIdAndStatusIn(UUID vehicleId, List<RentalStatus> statuses);
    List<Rental> findByStatusIn(List<RentalStatus> statuses);
    List<Rental> findByStatusInAndCreatedAtBefore(List<RentalStatus> statuses, java.time.LocalDateTime cutoff);

    @org.springframework.data.jpa.repository.Query("SELECT COALESCE(SUM(r.totalAmount), 0) FROM Rental r WHERE r.ownerId = :ownerId AND r.status = 'COMPLETED' AND r.updatedAt BETWEEN :from AND :to")
    Long sumRevenueByOwnerAndPeriod(@org.springframework.data.repository.query.Param("ownerId") UUID ownerId, @org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from, @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to);

    @org.springframework.data.jpa.repository.Query("SELECT COALESCE(SUM(r.totalAmount), 0) FROM Rental r WHERE r.status = 'COMPLETED' AND r.updatedAt BETWEEN :from AND :to")
    Long sumTotalRevenueByPeriod(@org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from, @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to);

    long countByStatusAndCreatedAtBetween(RentalStatus status, java.time.LocalDateTime from, java.time.LocalDateTime to);

    long countByCreatedAtBetween(java.time.LocalDateTime from, java.time.LocalDateTime to);
}
