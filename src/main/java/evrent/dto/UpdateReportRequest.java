package evrent.dto;

import evrent.enums.ReportStatus;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateReportRequest {
    @NotNull
    private ReportStatus status;
    @Size(max = 2000)
    private String adminNotes;
}
