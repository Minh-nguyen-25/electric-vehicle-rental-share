package evrent.service;

import tools.jackson.databind.ObjectMapper;
import evrent.dto.LocationTrackingResponse;
import evrent.entity.Vehicle;
import evrent.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class TheftAlertSubscriber implements MessageListener {

    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, String> redisTemplate;
    private final VehicleRepository vehicleRepository;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    private static final String STATE_KEY_PREFIX = "alert:state:";
    private static final String COOLDOWN_KEY_PREFIX = "alert:cooldown:";
    
    // Ngưỡng cảnh báo theo yêu cầu
    private static final double MAX_DISTANCE_KM = 300.0;
    private static final long MAX_STILL_HOURS = 10;
    private static final double NOISE_THRESHOLD_KM = 0.05; // 50 mét

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String body = new String(message.getBody());
            LocationTrackingResponse payload = objectMapper.readValue(body, LocationTrackingResponse.class);
            processTheftAlert(payload);
        } catch (Exception e) {
            log.error("Lỗi xử lý Theft Alert: {}", e.getMessage(), e);
        }
    }

    private void processTheftAlert(LocationTrackingResponse payload) {
        String vehicleIdStr = payload.getVehicleId().toString();
        String stateKey = STATE_KEY_PREFIX + vehicleIdStr;
        
        Double currentLat = payload.getLatitude();
        Double currentLng = payload.getLongitude();
        long currentTimeMillis = payload.getTimestamp().toEpochMilli();

        Map<Object, Object> state = redisTemplate.opsForHash().entries(stateKey);

        Double homeLat;
        Double homeLng;
        String ownerId;
        Long lastMovedTime;
        Double lastLat;
        Double lastLng;

        if (state.isEmpty()) {
            // Cache miss, load from DB
            Optional<Vehicle> vehicleOpt = vehicleRepository.findById(payload.getVehicleId());
            if (vehicleOpt.isEmpty()) return;
            
            Vehicle vehicle = vehicleOpt.get();
            ownerId = vehicle.getOwnerId().toString();
            // Fallback to currentLat if homeLat is null (for old records)
            homeLat = vehicle.getHomeLat() != null ? vehicle.getHomeLat() : (vehicle.getCurrentLat() != null ? vehicle.getCurrentLat() : currentLat);
            homeLng = vehicle.getHomeLng() != null ? vehicle.getHomeLng() : (vehicle.getCurrentLng() != null ? vehicle.getCurrentLng() : currentLng);
            
            lastMovedTime = currentTimeMillis;
            lastLat = currentLat;
            lastLng = currentLng;
            
            saveStateToRedis(stateKey, homeLat, homeLng, ownerId, lastMovedTime, lastLat, lastLng);
        } else {
            homeLat = Double.parseDouble(state.get("homeLat").toString());
            homeLng = Double.parseDouble(state.get("homeLng").toString());
            ownerId = state.get("ownerId").toString();
            lastMovedTime = Long.parseLong(state.get("lastMovedTime").toString());
            lastLat = Double.parseDouble(state.get("lastLat").toString());
            lastLng = Double.parseDouble(state.get("lastLng").toString());
        }

        boolean shouldAlert = false;
        String alertMessage = "";
        
        // 1. Kiểm tra cách vị trí ban đầu quá 300km
        double distanceFromHome = haversine(currentLat, currentLng, homeLat, homeLng);
        if (distanceFromHome > MAX_DISTANCE_KM) {
            shouldAlert = true;
            alertMessage = String.format("Cảnh báo: Xe đã di chuyển cách vị trí gốc %.2f km (vượt ngưỡng 300km).", distanceFromHome);
        }

        // 2. Kiểm tra đứng yên quá 10 tiếng
        double distanceFromLast = haversine(currentLat, currentLng, lastLat, lastLng);
        if (distanceFromLast > NOISE_THRESHOLD_KM) {
            // Xe có di chuyển -> cập nhật lại lastMovedTime
            lastMovedTime = currentTimeMillis;
            lastLat = currentLat;
            lastLng = currentLng;
            // Update to Redis
            redisTemplate.opsForHash().put(stateKey, "lastMovedTime", String.valueOf(lastMovedTime));
            redisTemplate.opsForHash().put(stateKey, "lastLat", String.valueOf(lastLat));
            redisTemplate.opsForHash().put(stateKey, "lastLng", String.valueOf(lastLng));
        } else {
            // Xe đứng yên, kiểm tra thời gian
            long hoursStill = (currentTimeMillis - lastMovedTime) / (1000 * 60 * 60);
            if (hoursStill >= MAX_STILL_HOURS) {
                shouldAlert = true;
                if (alertMessage.isEmpty()) {
                    alertMessage = String.format("Cảnh báo: Xe đang đứng yên không di chuyển trong hơn %d tiếng.", hoursStill);
                } else {
                    alertMessage += String.format(" Đồng thời xe cũng đứng yên trong %d tiếng.", hoursStill);
                }
            }
        }

        if (shouldAlert) {
            triggerAlert(vehicleIdStr, ownerId, alertMessage);
        }
    }

    private void saveStateToRedis(String key, Double homeLat, Double homeLng, String ownerId, Long lastMovedTime, Double lastLat, Double lastLng) {
        redisTemplate.opsForHash().put(key, "homeLat", String.valueOf(homeLat));
        redisTemplate.opsForHash().put(key, "homeLng", String.valueOf(homeLng));
        redisTemplate.opsForHash().put(key, "ownerId", ownerId);
        redisTemplate.opsForHash().put(key, "lastMovedTime", String.valueOf(lastMovedTime));
        redisTemplate.opsForHash().put(key, "lastLat", String.valueOf(lastLat));
        redisTemplate.opsForHash().put(key, "lastLng", String.valueOf(lastLng));
        // Đặt TTL cho key này khoảng 7 ngày nếu cần, hoặc không để TTL
        redisTemplate.expire(key, 7, TimeUnit.DAYS);
    }

    private void triggerAlert(String vehicleId, String ownerIdStr, String alertMessage) {
        String cooldownKey = COOLDOWN_KEY_PREFIX + vehicleId;
        // SET NX EX 1800 (30 phút)
        Boolean isSet = redisTemplate.opsForValue().setIfAbsent(cooldownKey, "1", 30, TimeUnit.MINUTES);
        
        if (Boolean.TRUE.equals(isSet)) {
            log.warn("THEFT ALERT cho xe {}: {}", vehicleId, alertMessage);
            java.util.UUID ownerId = java.util.UUID.fromString(ownerIdStr);
            
            // Lưu vào DB
            notificationService.createNotification(
                    ownerId,
                    "CẢNH BÁO AN NINH XE",
                    alertMessage,
                    "THEFT_ALERT",
                    vehicleId
            );

            // Bắn WebSocket xuống cho owner
            messagingTemplate.convertAndSend("/topic/owner/" + ownerId + "/alerts", 
                    (Object) Map.of("vehicleId", vehicleId, "message", alertMessage, "type", "THEFT_ALERT"));
        }
    }

    private double haversine(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371; // Radius of the earth in km
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c; // in km
    }
}
