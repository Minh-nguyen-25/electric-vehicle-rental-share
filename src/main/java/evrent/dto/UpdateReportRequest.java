package evrent.dto;

import evrent.enums.ReportStatus;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateReportRequest {
    private ReportStatus status;
    private String adminNotes;
}
