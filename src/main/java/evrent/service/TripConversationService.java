package evrent.service;

import evrent.dto.TripConversationDTO;

import java.util.List;
import java.util.UUID;

public interface TripConversationService {
    // Lấy hoặc tạo phòng chat giữa user hiện tại và otherUserId cho 1 bài post
    TripConversationDTO getOrCreateConversation(UUID postId, UUID otherUserId);
    
    // Lấy danh sách phòng chat của user hiện tại
    List<TripConversationDTO> getMyConversations();
    
    // Đánh dấu đã đọc
    void markAsRead(UUID conversationId);
}
