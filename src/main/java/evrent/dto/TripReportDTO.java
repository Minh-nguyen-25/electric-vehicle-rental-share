package evrent.dto;

import jakarta.validation.constraints.*;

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
    @NotNull
    private TripReportReason reason;
    @Size(max = 4000)
    private String description;
    @Size(max = 10)
    private List<@Size(max = 500) String> evidenceUrls;
    private ReportStatus status;
    private String adminNotes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
