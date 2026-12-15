package evrent.service;

import evrent.dto.TripMessageDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRedisSubscriber implements MessageListener {

    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String jsonStr = new String(message.getBody(), StandardCharsets.UTF_8);
            TripMessageDTO msgDTO = objectMapper.readValue(jsonStr, TripMessageDTO.class);
            
            // Broadcast to the specific conversation topic
            String dest = "/topic/chat/" + msgDTO.getConversationId();
            messagingTemplate.convertAndSend(dest, msgDTO);
            
            // Broadcast to the recipient's global inbox topic
            if (msgDTO.getRecipientId() != null) {
                String userDest = "/topic/user/" + msgDTO.getRecipientId() + "/chat";
                messagingTemplate.convertAndSend(userDest, msgDTO);
            }
            
        } catch (Exception e) {
            log.error("Lỗi parse chat message từ Redis: {}", e.getMessage());
        }
    }
}
