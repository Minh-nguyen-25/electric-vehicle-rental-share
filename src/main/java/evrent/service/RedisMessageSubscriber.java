package evrent.service;

import tools.jackson.databind.ObjectMapper;
import evrent.dto.LocationTrackingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Lắng nghe Redis Pub/Sub channel "vehicle_location_updates"
 * Khi nhận được message -> đẩy ra WebSocket topic riêng của xe /topic/vehicle/{vehicleId}
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisMessageSubscriber implements MessageListener {

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    // Topic theo từng xe; quyền subscribe được kiểm tra trong WebSocketAuthInterceptor
    private static final String WS_TOPIC_PREFIX = "/topic/vehicle/";

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String body = new String(message.getBody());
            LocationTrackingResponse payload = objectMapper.readValue(body, LocationTrackingResponse.class);

            // Chỉ chủ xe, admin và người đang thuê (ACTIVE) mới subscribe được topic này
            messagingTemplate.convertAndSend(WS_TOPIC_PREFIX + payload.getVehicleId(), payload);

            log.debug("Broadcasted vehicle {} location via WebSocket", payload.getVehicleId());
        } catch (Exception e) {
            log.error("Lỗi xử lý Redis message: {}", e.getMessage());
        }
    }
}
