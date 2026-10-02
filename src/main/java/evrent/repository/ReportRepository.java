package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import evrent.entity.Report;
import evrent.enums.ReportStatus;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID> {
    List<Report> findByReporterId(UUID reporterId);
    List<Report> findByReportedUserId(UUID reportedUserId);
    List<Report> findByStatus(ReportStatus status);
    long countByReportedUserId(UUID reportedUserId);
    
    @Query("SELECT r.reportedUserId, COUNT(r) FROM Report r GROUP BY r.reportedUserId HAVING COUNT(r) >= :threshold")
    List<Object[]> findFrequentlyReportedUsers(@Param("threshold") long threshold);
}
