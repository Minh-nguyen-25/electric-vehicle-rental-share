package evrent.service;

import evrent.dto.TripMessageDTO;
import java.util.List;
import java.util.UUID;

public interface TripMessageService {
    // Lưu tin nhắn vào database và publish lên Redis
    TripMessageDTO sendMessage(TripMessageDTO messageDTO);
    
    // Lấy lịch sử tin nhắn
    List<TripMessageDTO> getMessages(UUID conversationId);
}
