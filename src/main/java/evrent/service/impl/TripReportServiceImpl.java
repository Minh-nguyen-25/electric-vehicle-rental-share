package evrent.service.impl;

import evrent.dto.TripReportDTO;
import evrent.entity.TripReport;
import evrent.enums.ReportStatus;
import evrent.repository.TripReportRepository;
import evrent.security.SecurityUtils;
import evrent.service.TripReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class TripReportServiceImpl implements TripReportService {

    private final TripReportRepository reportRepository;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public TripReportDTO createReport(TripReportDTO request) {
        UUID reporterId = securityUtils.currentProfileId();
        
        String urlsJson = "[]";
        try {
            if (request.getEvidenceUrls() != null) {
                urlsJson = objectMapper.writeValueAsString(request.getEvidenceUrls());
            }
        } catch (Exception e) {
            log.error("Lỗi parse evidence urls", e);
        }

        TripReport report = TripReport.builder()
                .reporterId(reporterId)
                .reportedUserId(request.getReportedUserId())
                .reportedPostId(request.getReportedPostId())
                .reason(request.getReason())
                .description(request.getDescription())
                .evidenceUrls(urlsJson)
                .status(ReportStatus.PENDING)
                .build();
        
        report = reportRepository.save(report);
        return mapToDTO(report);
    }

    @Override
    public List<TripReportDTO> getMyReports() {
        UUID reporterId = securityUtils.currentProfileId();
        return reportRepository.findByReporterId(reporterId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    private TripReportDTO mapToDTO(TripReport report) {
        List<String> urls = new ArrayList<>();
        try {
            if (report.getEvidenceUrls() != null) {
                urls = objectMapper.readValue(report.getEvidenceUrls(), new TypeReference<List<String>>() {});
            }
        } catch (Exception e) {
            log.error("Lỗi parse evidence urls", e);
        }

        return TripReportDTO.builder()
                .id(report.getId())
                .reporterId(report.getReporterId())
                .reportedUserId(report.getReportedUserId())
                .reportedPostId(report.getReportedPostId())
                .reason(report.getReason())
                .description(report.getDescription())
                .evidenceUrls(urls)
                .status(report.getStatus())
                .adminNotes(report.getAdminNotes())
                .createdAt(report.getCreatedAt())
                .updatedAt(report.getUpdatedAt())
                .build();
    }
}
