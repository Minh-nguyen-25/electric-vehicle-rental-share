package evrent.service;

import evrent.dto.LocationTrackingRequest;
import evrent.dto.LocationTrackingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocationTrackingService {

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final TheftAlertService theftAlertService;

    @Value("${app.tracking.redis-channel}")
    private String trackingChannel;

    // Key Redis GEO để lưu trạng thái vị trí hiện tại của tất cả xe
    private static final String GEO_KEY = "vehicle:geo:current";
    // Hash key lưu metadata (speed, battery) theo vehicleId
    private static final String META_KEY_PREFIX = "vehicle:meta:";

    /**
     * Xử lý tọa độ mới từ xe:
     * 1. Lưu/cập nhật vị trí hiện tại vào Redis GEO
     * 2. Lưu metadata vào Redis Hash
     * 3. Publish payload lên Redis Pub/Sub để broadcast qua WebSocket
     */
    public LocationTrackingResponse processLocation(LocationTrackingRequest request) {
        UUID vehicleId = request.getVehicleId();

        // 1. Lưu tọa độ mới vào Redis GEO (đè lên vị trí cũ)
        redisTemplate.opsForGeo().add(
                GEO_KEY,
                new Point(request.getLongitude(), request.getLatitude()),
                vehicleId.toString()
        );

        // 2. Lưu metadata vào Redis Hash (dùng String)
        String metaKey = META_KEY_PREFIX + vehicleId;
        if (request.getSpeedKmh() != null) {
            redisTemplate.opsForHash().put(metaKey, "speedKmh", String.valueOf(request.getSpeedKmh()));
        }
        if (request.getBatteryPercent() != null) {
            redisTemplate.opsForHash().put(metaKey, "batteryPercent", String.valueOf(request.getBatteryPercent()));
        }
        // When the position was received: the batch sync skips vehicles that stopped reporting.
        redisTemplate.opsForHash().put(metaKey, "updatedAtMs", String.valueOf(System.currentTimeMillis()));

        // 3. Tạo payload response
        LocationTrackingResponse payload = LocationTrackingResponse.builder()
                .vehicleId(vehicleId)
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .speedKmh(request.getSpeedKmh())
                .batteryPercent(request.getBatteryPercent())
                .timestamp(Instant.now())
                .build();

        // 4. Theft heuristics run here, once per position (not on every instance via Pub/Sub)
        theftAlertService.evaluate(payload);

        // 5. Publish lên Redis Pub/Sub channel -> mọi instance đẩy WebSocket cho client của mình
        try {
            String message = objectMapper.writeValueAsString(payload);
            redisTemplate.convertAndSend(trackingChannel, message);
            log.debug("Published location for vehicle {} -> [{}, {}]",
                    vehicleId, request.getLatitude(), request.getLongitude());
        } catch (JacksonException e) {
            log.error("Lỗi serialize payload tracking cho vehicle {}: {}", vehicleId, e.getMessage());
        }

        return payload;
    }
}
