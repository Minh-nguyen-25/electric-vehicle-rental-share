package evrent.service.impl;

import evrent.dto.CreateReportRequest;
import evrent.entity.Report;
import evrent.enums.ReportStatus;
import evrent.repository.ReportRepository;
import evrent.service.NotificationService;
import evrent.service.ReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class ReportServiceImpl implements ReportService {

    private final ReportRepository reportRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public Report createReport(UUID reporterId, CreateReportRequest request) {
        Report report = Report.builder()
                .reporterId(reporterId)
                .reportedUserId(request.getReportedUserId())
                .rentalId(request.getRentalId())
                .reason(request.getReason())
                .description(request.getDescription())
                .status(ReportStatus.PENDING)
                .build();

        Report saved = reportRepository.save(report);
        log.info("Report created: {} reported {} for reason: {}", reporterId, request.getReportedUserId(), request.getReason());
        return saved;
    }

    @Override
    public List<Report> getMyReports(UUID userId) {
        return reportRepository.findByReporterId(userId);
    }
}
