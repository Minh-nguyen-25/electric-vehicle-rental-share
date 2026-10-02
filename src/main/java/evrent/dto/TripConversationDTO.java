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
public class TripConversationDTO {
    private UUID id;
    private UUID postId;
    private UUID postAuthorId;
    private UUID otherUserId;
    private String otherUserName;
    private String otherUserAvatar;
    private UUID bookingId;
    private TripMessageDTO lastMessage;
    private long unreadCount;
    private LocalDateTime updatedAt;
}
