package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripLocationPointDTO {
    private Double latitude;
    private Double longitude;
    private LocalDateTime recordedAt;
}
