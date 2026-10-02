package evrent.service;

import evrent.dto.TripReportDTO;
import java.util.List;
import java.util.UUID;

public interface TripReportService {
    TripReportDTO createReport(TripReportDTO request);
    List<TripReportDTO> getMyReports();
    // Admin methods can be added later
}
