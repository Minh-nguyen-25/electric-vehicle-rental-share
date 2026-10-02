package evrent.dto;

import evrent.enums.TripBookingStatus;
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
public class TripBookingResponseDTO {
    private UUID id;
    private UUID postId;
    private String postOriginName;
    private String postDestinationName;
    private LocalDateTime postDepartureTime;
    private String postAuthorName;
    private UUID passengerId;
    private String passengerName;
    private String passengerAvatar;
    private Long agreedPrice;
    private String customPickup;
    private Double customPickupLat;
    private Double customPickupLng;
    private String customDropoff;
    private Double customDropoffLat;
    private Double customDropoffLng;
    private Integer seatsBooked;
    private String note;
    private TripBookingStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
