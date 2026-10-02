package evrent.dto;

import evrent.enums.ReportStatus;
import evrent.enums.TripReportReason;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripReportDTO {
    private UUID id;
    private UUID reporterId;
    private UUID reportedUserId;
    private UUID reportedPostId;
    private TripReportReason reason;
    private String description;
    private List<String> evidenceUrls;
    private ReportStatus status;
    private String adminNotes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
