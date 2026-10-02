package evrent.dto;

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
    private UUID conversationId;
    private UUID senderId;
    private UUID recipientId; // For global inbox routing
    private String senderName;
    private String senderAvatar;
    private TripMessageType messageType;
    private String content;
    private String mediaUrl;
    private String mediaThumbnailUrl;
    private Double latitude;
    private Double longitude;
    private UUID bookingId;
    private LocalDateTime sentAt;
    private Boolean isRead;
}
