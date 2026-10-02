package evrent.service;

import evrent.dto.*;
import evrent.entity.Report;
import evrent.enums.ReportStatus;

import java.util.List;
import java.util.UUID;

public interface AdminService {
    DashboardStatsResponse getDashboardStats(int month, int year);
    List<LowRatedOwnerResponse> getLowRatedOwners(double threshold, int minReviews);
    void banUser(UUID userId, String reason);
    void unbanUser(UUID userId);
    List<Report> getAllReports(ReportStatus status);
    void updateReportStatus(UUID reportId, ReportStatus status, String adminNotes);
    List<ReportedUserResponse> getFrequentlyReportedUsers(int threshold);
    List<OwnerRevenueResponse> getOwnerRevenuesByMonth(int month, int year);
}
