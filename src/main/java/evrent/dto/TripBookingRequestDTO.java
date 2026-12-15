package evrent.dto;

import jakarta.validation.constraints.*;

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
    @NotNull
    private UUID postId;
    private UUID conversationId; // Để gửi tin nhắn yêu cầu vào đúng khung chat
    @PositiveOrZero
    private Long agreedPrice;
    @Size(max = 500)
    private String customPickup;
    @DecimalMin("-90") @DecimalMax("90")
    private Double customPickupLat;
    @DecimalMin("-180") @DecimalMax("180")
    private Double customPickupLng;
    @Size(max = 500)
    private String customDropoff;
    @DecimalMin("-90") @DecimalMax("90")
    private Double customDropoffLat;
    @DecimalMin("-180") @DecimalMax("180")
    private Double customDropoffLng;
    @Min(1) @Max(50)
    private Integer seatsBooked;
    @Size(max = 1000)
    private String note;
}
