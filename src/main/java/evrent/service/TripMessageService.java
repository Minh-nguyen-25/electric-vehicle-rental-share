package evrent.service;

import evrent.dto.TripMessageDTO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface TripMessageService {
    // Lưu tin nhắn vào database và publish lên Redis
    TripMessageDTO sendMessage(TripMessageDTO messageDTO);
    
    // Lấy lịch sử tin nhắn
    /** Up to {@code limit} messages older than {@code before} (newest page when null), oldest first. */
    List<TripMessageDTO> getMessages(UUID conversationId, LocalDateTime before, int limit);
}
