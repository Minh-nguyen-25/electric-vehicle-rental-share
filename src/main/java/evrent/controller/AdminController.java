package evrent.controller;

import evrent.dto.*;
import evrent.dto.response.ReportResponse;
import evrent.dto.response.ResponseMapper;
import evrent.entity.AuditLog;
import evrent.enums.ReportStatus;
import evrent.repository.AuditLogRepository;
import evrent.service.AdminService;
import evrent.service.CommissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final ResponseMapper mapper;
    private final AuditLogRepository auditLogRepository;
    private final CommissionService commissionService;

    // ─── DASHBOARD ────────────────────────────────────────────

    @GetMapping("/dashboard/stats")
    public ResponseEntity<ApiResponse<DashboardStatsResponse>> getDashboardStats(
            @RequestParam(defaultValue = "0") int month,
            @RequestParam(defaultValue = "0") int year) {
        if (month == 0) month = LocalDate.now().getMonthValue();
        if (year == 0) year = LocalDate.now().getYear();
        return ResponseEntity.ok(ApiResponse.success(adminService.getDashboardStats(month, year)));
    }

    // ─── LOW-RATED OWNERS ─────────────────────────────────────

    @GetMapping("/owners/low-rated")
    public ResponseEntity<ApiResponse<List<LowRatedOwnerResponse>>> getLowRatedOwners(
            @RequestParam(defaultValue = "4.0") double threshold,
            @RequestParam(defaultValue = "3") int minReviews) {
        return ResponseEntity.ok(ApiResponse.success(
                adminService.getLowRatedOwners(threshold, minReviews)));
    }

    // ─── BAN / UNBAN ──────────────────────────────────────────

    @PostMapping("/users/{id}/ban")
    public ResponseEntity<ApiResponse<Void>> banUser(
            @PathVariable UUID id,
            @Valid @RequestBody BanUserRequest request) {
        adminService.banUser(id, request.getReason());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @PostMapping("/users/{id}/unban")
    public ResponseEntity<ApiResponse<Void>> unbanUser(@PathVariable UUID id) {
        adminService.unbanUser(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    // ─── REPORTS ───────────────────────────────────────────────

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<List<ReportResponse>>> getAllReports(
            @RequestParam(required = false) ReportStatus status) {
        return ResponseEntity.ok(ApiResponse.success(mapper.reports(adminService.getAllReports(status))));
    }

    @PutMapping("/reports/{id}")
    public ResponseEntity<ApiResponse<Void>> updateReport(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateReportRequest request) {
        adminService.updateReportStatus(id, request.getStatus(), request.getAdminNotes());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @GetMapping("/users/frequently-reported")
    public ResponseEntity<ApiResponse<List<ReportedUserResponse>>> getFrequentlyReportedUsers(
            @RequestParam(defaultValue = "3") int threshold) {
        return ResponseEntity.ok(ApiResponse.success(
                adminService.getFrequentlyReportedUsers(threshold)));
    }

    // ─── COMMISSIONS ──────────────────────────────────────────

    @GetMapping("/commissions")
    public ResponseEntity<ApiResponse<List<CommissionDetailResponse>>> getCommissions(
            @RequestParam(defaultValue = "0") int month,
            @RequestParam(defaultValue = "0") int year) {
        if (month == 0) month = LocalDate.now().getMonthValue();
        if (year == 0) year = LocalDate.now().getYear();
        return ResponseEntity.ok(ApiResponse.success(
                commissionService.getCommissionsByPeriod(month, year)));
    }

    @PostMapping("/commissions/generate")
    public ResponseEntity<ApiResponse<Void>> generateCommissions(
            @RequestParam(defaultValue = "0") int month,
            @RequestParam(defaultValue = "0") int year) {
        if (month == 0) {
            // Mặc định tính cho tháng trước
            LocalDate lastMonth = LocalDate.now().minusMonths(1);
            month = lastMonth.getMonthValue();
            year = lastMonth.getYear();
        }
        commissionService.generateMonthlyCommissions(month, year);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @PostMapping("/commissions/{id}/pay")
    public ResponseEntity<ApiResponse<Void>> markCommissionPaid(@PathVariable UUID id) {
        commissionService.markAsPaid(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @GetMapping("/revenue/owners")
    public ResponseEntity<ApiResponse<List<OwnerRevenueResponse>>> getOwnerRevenues(
            @RequestParam int month,
            @RequestParam int year) {
        return ResponseEntity.ok(ApiResponse.success(adminService.getOwnerRevenuesByMonth(month, year)));
    }

    // ─── AUDIT ─────────────────────────────────────────────────

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<List<AuditLog>>> getAuditLogs(
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(defaultValue = "100") int limit) {
        List<AuditLog> logs = targetType != null && targetId != null
                ? auditLogRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId)
                : auditLogRepository.findByOrderByCreatedAtDesc(
                        PageRequest.of(0, Math.min(Math.max(limit, 1), 500)));
        return ResponseEntity.ok(ApiResponse.success(logs));
    }
}
