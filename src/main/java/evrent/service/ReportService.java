package evrent.service;

import evrent.dto.CreateReportRequest;
import evrent.entity.Report;

import java.util.List;
import java.util.UUID;

public interface ReportService {
    Report createReport(UUID reporterId, CreateReportRequest request);
    List<Report> getMyReports(UUID userId);
}
