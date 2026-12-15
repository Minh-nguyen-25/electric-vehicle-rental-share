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

    /**
     * Vehicles whose slot-holding rentals overlap a requested window, with the same rule as the
     * ex_rentals_no_overlap constraint (V4): [start, end + buffer) against [start, end + buffer).
     */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT DISTINCT r.vehicle_id FROM rentals r
            JOIN vehicles v ON v.id = r.vehicle_id
            WHERE r.status IN ('PENDING_APPROVAL', 'AWAITING_PAYMENT', 'APPROVED', 'ACTIVE')
              AND tsrange(r.start_time, r.end_time + r.buffer_minutes * INTERVAL '1 minute', '[)')
               && tsrange(CAST(:start AS timestamp),
                          CAST(:end AS timestamp) + (CASE WHEN v.vehicle_type = 'CAR' THEN 120 ELSE 30 END) * INTERVAL '1 minute', '[)')
            """, nativeQuery = true)
    List<UUID> findVehicleIdsBlockedBetween(@org.springframework.data.repository.query.Param("start") java.time.LocalDateTime start,
                                            @org.springframework.data.repository.query.Param("end") java.time.LocalDateTime end);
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
