package evrent.dto.response;

import evrent.entity.Report;
import evrent.enums.ReportStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        UUID reporterId,
        ProfileSummaryResponse reporter,
        UUID reportedUserId,
        ProfileSummaryResponse reportedUser,
        UUID rentalId,
        String reason,
        String description,
        ReportStatus status,
        String adminNotes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static ReportResponse from(Report r) {
        return new ReportResponse(r.getId(), r.getReporterId(), ProfileSummaryResponse.from(r.getReporter()),
                r.getReportedUserId(), ProfileSummaryResponse.from(r.getReportedUser()), r.getRentalId(),
                r.getReason(), r.getDescription(), r.getStatus(), r.getAdminNotes(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
