package evrent.dto.response;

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
}
