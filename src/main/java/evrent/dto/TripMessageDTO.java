package evrent.dto;

import jakarta.validation.constraints.*;

import evrent.enums.TripMessageType;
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
public class TripMessageDTO {
    private UUID id;
    @NotNull
    private UUID conversationId;
    private UUID senderId;
    private UUID recipientId; // For global inbox routing
    private String senderName;
    private String senderAvatar;
    @NotNull
    private TripMessageType messageType;
    @Size(max = 4000)
    private String content;
    @Size(max = 500)
    @Pattern(regexp = "^/uploads/chat/[0-9a-fA-F-]{36}/[0-9a-fA-F-]{36}\\.(jpg|png|webp|mp4)$", message = "mediaUrl phải là tệp đã tải lên qua /trip-chat/upload")
    private String mediaUrl;
    @Size(max = 500)
    private String mediaThumbnailUrl;
    @DecimalMin("-90") @DecimalMax("90")
    private Double latitude;
    @DecimalMin("-180") @DecimalMax("180")
    private Double longitude;
    private UUID bookingId;
    private LocalDateTime sentAt;
    private Boolean isRead;
}
