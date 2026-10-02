package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.TripReport;
import evrent.enums.ReportStatus;

import java.util.List;
import java.util.UUID;

@Repository
public interface TripReportRepository extends JpaRepository<TripReport, UUID> {

    List<TripReport> findByStatus(ReportStatus status);

    List<TripReport> findByReporterId(UUID reporterId);

    List<TripReport> findByReportedUserId(UUID reportedUserId);

    long countByReportedUserId(UUID reportedUserId);
}
