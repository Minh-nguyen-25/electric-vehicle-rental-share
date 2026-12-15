package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.dto.CreateReportRequest;
import evrent.dto.response.ReportResponse;
import evrent.dto.response.ResponseMapper;
import evrent.entity.Report;
import evrent.security.SecurityUtils;
import evrent.service.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final ResponseMapper mapper;
    private final SecurityUtils securityUtils;

    @PostMapping
    public ResponseEntity<ApiResponse<ReportResponse>> createReport(@Valid @RequestBody CreateReportRequest request) {
        UUID reporterId = securityUtils.currentProfileId();
        Report report = reportService.createReport(reporterId, request);
        return ResponseEntity.ok(ApiResponse.success(mapper.report(report)));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<ReportResponse>>> getMyReports() {
        UUID userId = securityUtils.currentProfileId();
        List<Report> reports = reportService.getMyReports(userId);
        return ResponseEntity.ok(ApiResponse.success(mapper.reports(reports)));
    }
}
