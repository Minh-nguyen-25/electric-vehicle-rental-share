package evrent.dto;

import lombok.*;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateReportRequest {
    private UUID reportedUserId;
    private UUID rentalId;
    private String reason;
    private String description;
}
