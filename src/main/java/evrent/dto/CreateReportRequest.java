package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.*;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateReportRequest {
    @NotNull
    private UUID reportedUserId;
    private UUID rentalId;
    @NotBlank @Size(max = 255)
    private String reason;
    @Size(max = 4000)
    private String description;
}
