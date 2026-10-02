package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripLocationShareDTO {
    private UUID id;
    private UUID bookingId;
    private String shareToken;
    private String driverName;
    private String driverPhone;
    private String vehiclePlate;
    private Boolean isActive;
    private LocalDateTime expiresAt;
    private String shareUrl;
}
