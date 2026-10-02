package evrent.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UpdateRentalRequest {
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String notes;
}
