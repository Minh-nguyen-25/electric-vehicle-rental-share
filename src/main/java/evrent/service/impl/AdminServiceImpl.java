package evrent.service.impl;

import evrent.domain.RentalPricing;
import evrent.dto.*;
import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.entity.Report;
import evrent.enums.ReportStatus;
import evrent.enums.Role;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.CommissionInvoiceRepository;
import evrent.repository.ProfileRepository;
import evrent.repository.RentalRepository;
import evrent.repository.ReportRepository;
import evrent.repository.ReviewRepository;
import evrent.security.RefreshTokenService;
import evrent.service.AdminService;
import evrent.service.AuditService;
import evrent.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class AdminServiceImpl implements AdminService {

    private final ProfileRepository profileRepository;
    private final AuditService auditService;
    private final RefreshTokenService refreshTokenService;
    private final RentalRepository rentalRepository;
    private final ReviewRepository reviewRepository;
    private final ReportRepository reportRepository;
    private final CommissionInvoiceRepository commissionInvoiceRepository;
    private final NotificationService notificationService;

    @Override
    public DashboardStatsResponse getDashboardStats(int month, int year) {
        // Khoảng thời gian tháng hiện tại
        YearMonth currentYM = YearMonth.of(year, month);
        LocalDateTime currentFrom = currentYM.atDay(1).atStartOfDay();
        LocalDateTime currentTo = currentYM.atEndOfMonth().atTime(23, 59, 59);

        // Khoảng thời gian tháng trước
        YearMonth prevYM = currentYM.minusMonths(1);
        LocalDateTime prevFrom = prevYM.atDay(1).atStartOfDay();
        LocalDateTime prevTo = prevYM.atEndOfMonth().atTime(23, 59, 59);

        // Thống kê tháng hiện tại
        long currentUsers = profileRepository.countByRoleAndCreatedAtBetween(Role.USER, currentFrom, currentTo);
        long currentOwners = profileRepository.countByRoleAndCreatedAtBetween(Role.OWNER, currentFrom, currentTo);
        long currentRentals = rentalRepository.countByCreatedAtBetween(currentFrom, currentTo);
        Long currentRevenue = rentalRepository.sumTotalRevenueByPeriod(currentFrom, currentTo);
        if (currentRevenue == null) currentRevenue = 0L;

        // Thống kê tháng trước
        long prevUsers = profileRepository.countByRoleAndCreatedAtBetween(Role.USER, prevFrom, prevTo);
        long prevOwners = profileRepository.countByRoleAndCreatedAtBetween(Role.OWNER, prevFrom, prevTo);
        long prevRentals = rentalRepository.countByCreatedAtBetween(prevFrom, prevTo);
        Long prevRevenue = rentalRepository.sumTotalRevenueByPeriod(prevFrom, prevTo);
        if (prevRevenue == null) prevRevenue = 0L;

        // Tổng toàn hệ thống
        long totalUsers = profileRepository.countByRole(Role.USER);
        long totalOwners = profileRepository.countByRole(Role.OWNER);
        long totalRentals = rentalRepository.count();
        Long totalRevenue = rentalRepository.sumTotalRevenueByPeriod(
                LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.now());
        if (totalRevenue == null) totalRevenue = 0L;

        return DashboardStatsResponse.builder()
                .totalUsers(totalUsers)
                .totalOwners(totalOwners)
                .totalRentals(totalRentals)
                .totalRevenue(totalRevenue)
                .prevMonthUsers(prevUsers)
                .prevMonthOwners(prevOwners)
                .prevMonthRentals(prevRentals)
                .prevMonthRevenue(prevRevenue)
                .usersGrowthPercent(calcGrowth(currentUsers, prevUsers))
                .ownersGrowthPercent(calcGrowth(currentOwners, prevOwners))
                .rentalsGrowthPercent(calcGrowth(currentRentals, prevRentals))
                .revenueGrowthPercent(calcGrowth(currentRevenue, prevRevenue))
                .month(month)
                .year(year)
                .build();
    }

    @Override
    public List<LowRatedOwnerResponse> getLowRatedOwners(double threshold, int minReviews) {
        List<Profile> owners = profileRepository.findByRole(Role.OWNER);
        List<LowRatedOwnerResponse> result = new ArrayList<>();

        for (Profile owner : owners) {
            Double avgRating = reviewRepository.getAverageRatingByOwnerId(owner.getId());
            if (avgRating == null) continue;

            long reviewCount = reviewRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId()).size();
            if (reviewCount < minReviews) continue;

            if (avgRating < threshold) {
                result.add(LowRatedOwnerResponse.builder()
                        .ownerId(owner.getId())
                        .fullName(owner.getFullName())
                        .email(owner.getEmail())
                        .phone(owner.getPhone())
                        .companyName(owner.getCompanyName())
                        .averageRating(Math.round(avgRating * 10.0) / 10.0)
                        .reviewCount(reviewCount)
                        .banned(Boolean.TRUE.equals(owner.getBanned()))
                        .build());
            }
        }

        result.sort(Comparator.comparingDouble(LowRatedOwnerResponse::getAverageRating));
        return result;
    }

    @Override
    @Transactional
    public void banUser(UUID userId, String reason) {
        Profile profile = profileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        profile.setBanned(true);
        profile.setBanReason(reason);
        profile.setBannedAt(LocalDateTime.now());
        refreshTokenService.revokeAllSessions(profile);
        profileRepository.save(profile);
        auditService.record("USER_BANNED", "PROFILE", userId, "reason=" + reason);

        // Gửi thông báo
        notificationService.createNotification(
                userId,
                "Tài khoản bị cấm",
                "Tài khoản của bạn đã bị cấm vĩnh viễn. Lý do: " + reason,
                "ACCOUNT_BANNED",
                userId.toString()
        );

        log.info("User {} has been banned. Reason: {}", userId, reason);
    }

    @Override
    @Transactional
    public void unbanUser(UUID userId) {
        Profile profile = profileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        profile.setBanned(false);
        profile.setBanReason(null);
        profile.setBannedAt(null);
        profileRepository.save(profile);
        auditService.record("USER_UNBANNED", "PROFILE", userId, null);

        notificationService.createNotification(
                userId,
                "Tài khoản đã được mở khóa",
                "Tài khoản của bạn đã được mở khóa. Vui lòng tuân thủ các chính sách của nền tảng.",
                "ACCOUNT_UNBANNED",
                userId.toString()
        );

        log.info("User {} has been unbanned", userId);
    }

    @Override
    public List<Report> getAllReports(ReportStatus status) {
        if (status != null) {
            return reportRepository.findByStatus(status);
        }
        return reportRepository.findAll();
    }

    @Override
    @Transactional
    public void updateReportStatus(UUID reportId, ReportStatus status, String adminNotes) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy báo cáo"));
        ReportStatus previous = report.getStatus();
        report.setStatus(status);
        report.setAdminNotes(adminNotes);
        reportRepository.save(report);
        auditService.record("REPORT_STATUS_CHANGED", "REPORT", reportId, previous + " -> " + status);
    }

    @Override
    public List<ReportedUserResponse> getFrequentlyReportedUsers(int threshold) {
        List<Object[]> results = reportRepository.findFrequentlyReportedUsers(threshold);
        List<ReportedUserResponse> responses = new ArrayList<>();

        for (Object[] row : results) {
            UUID userId = (UUID) row[0];
            long count = (Long) row[1];

            profileRepository.findById(userId).ifPresent(profile -> {
                List<Report> reports = reportRepository.findByReportedUserId(userId);
                List<String> reasons = reports.stream()
                        .map(Report::getReason)
                        .distinct()
                        .collect(Collectors.toList());

                responses.add(ReportedUserResponse.builder()
                        .userId(userId)
                        .fullName(profile.getFullName())
                        .email(profile.getEmail())
                        .phone(profile.getPhone())
                        .role(profile.getRole().name())
                        .reportCount(count)
                        .banned(Boolean.TRUE.equals(profile.getBanned()))
                        .reasons(reasons)
                        .build());
            });
        }

        responses.sort((a, b) -> Long.compare(b.getReportCount(), a.getReportCount()));
        return responses;
    }

    private double calcGrowth(long current, long previous) {
        if (previous == 0) return current > 0 ? 100.0 : 0.0;
        return Math.round(((double)(current - previous) / previous) * 1000.0) / 10.0;
    }

    @Override
    public List<OwnerRevenueResponse> getOwnerRevenuesByMonth(int month, int year) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDateTime from = ym.atDay(1).atStartOfDay();
        LocalDateTime to = ym.atEndOfMonth().atTime(23, 59, 59);

        List<Profile> owners = profileRepository.findByRole(Role.OWNER);
        return owners.stream().map(owner -> {
            Long revenue = rentalRepository.sumRevenueByOwnerAndPeriod(owner.getId(), from, to);
            if (revenue == null) revenue = 0L;
            
            Optional<CommissionInvoice> invoiceOpt = commissionInvoiceRepository.findByOwnerIdAndMonthAndYear(owner.getId(), month, year);
            String status = invoiceOpt.map(inv -> inv.getStatus().name()).orElse("CHƯA CHỐT");
            Long commission = invoiceOpt.map(CommissionInvoice::getCommissionAmount).orElse(RentalPricing.percentOf(revenue, 15.0));
            
            return OwnerRevenueResponse.builder()
                    .ownerId(owner.getId())
                    .ownerName(owner.getFullName())
                    .ownerEmail(owner.getEmail())
                    .companyName(owner.getCompanyName())
                    .revenue(revenue)
                    .commission(commission)
                    .status(status)
                    .build();
        }).filter(r -> r.getRevenue() > 0 || !r.getStatus().equals("CHƯA CHỐT"))
        .sorted((a, b) -> Long.compare(b.getRevenue(), a.getRevenue())).collect(Collectors.toList());
    }
}
