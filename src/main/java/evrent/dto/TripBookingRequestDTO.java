package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripBookingRequestDTO {
    private UUID postId;
    private UUID conversationId; // Để gửi tin nhắn yêu cầu vào đúng khung chat
    private Long agreedPrice;
    private String customPickup;
    private Double customPickupLat;
    private Double customPickupLng;
    private String customDropoff;
    private Double customDropoffLat;
    private Double customDropoffLng;
    private Integer seatsBooked;
    private String note;
}
