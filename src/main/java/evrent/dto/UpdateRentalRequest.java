package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UpdateRentalRequest {
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    @Size(max = 1000)
    private String notes;
}
