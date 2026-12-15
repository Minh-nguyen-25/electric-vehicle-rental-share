package evrent.service;

import evrent.dto.TripReportDTO;

import java.util.List;

public interface TripReportService {
    TripReportDTO createReport(TripReportDTO request);
    List<TripReportDTO> getMyReports();
    // Admin methods can be added later
}
