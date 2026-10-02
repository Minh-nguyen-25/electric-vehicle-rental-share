package evrent.service;

import evrent.dto.TripConversationDTO;
import java.util.List;
import java.util.UUID;

public interface TripConversationService {
    // Lấy hoặc tạo phòng chat giữa 2 user cho 1 bài post
    TripConversationDTO getOrCreateConversation(UUID postId, UUID userId1, UUID userId2);
    
    // Lấy danh sách phòng chat của user hiện tại
    List<TripConversationDTO> getMyConversations();
    
    // Đánh dấu đã đọc
    void markAsRead(UUID conversationId);
}
