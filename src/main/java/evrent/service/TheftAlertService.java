package evrent.service;

import evrent.dto.LocationTrackingResponse;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;
import evrent.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Theft heuristics for vehicles (P6-4).
 * <ul>
 *   <li>Far from home: evaluated once per received position, on the instance that received it.</li>
 *   <li>Stationary too long while rented: evaluated by a periodic job from a "last moved" index, so it
 *       fires even when the device stops reporting. One alert per stationary episode.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TheftAlertService {

    static final String STATE_KEY_PREFIX = "alert:state:";
    static final String LAST_MOVED_KEY = "alert:last-moved";
    static final String COOLDOWN_KEY_PREFIX = "alert:cooldown:";
    static final String STATIONARY_NOTIFIED_PREFIX = "alert:stationary-notified:";

    static final double MAX_DISTANCE_KM = 300.0;
    static final Duration MAX_STILL = Duration.ofHours(10);
    static final double NOISE_THRESHOLD_KM = 0.05;
    private static final long COOLDOWN_MINUTES = 30;

    private final RedisTemplate<String, String> redisTemplate;
    private final VehicleRepository vehicleRepository;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    /** Called for each received position. */
    public void evaluate(LocationTrackingResponse p) {
        try {
            evaluatePosition(p);
        } catch (RuntimeException e) {
            // Alerting must never break location ingestion.
            log.error("[TheftAlert] Could not evaluate vehicle {}", p.getVehicleId(), e);
        }
    }

    private void evaluatePosition(LocationTrackingResponse p) {
        String vehicleId = p.getVehicleId().toString();
        String stateKey = STATE_KEY_PREFIX + vehicleId;
        long now = p.getTimestamp().toEpochMilli();
        Map<Object, Object> state = redisTemplate.opsForHash().entries(stateKey);

        if (state.isEmpty()) {
            Vehicle v = vehicleRepository.findById(p.getVehicleId()).orElse(null);
            if (v == null) {
                return;
            }
            double homeLat = firstNonNull(v.getHomeLat(), v.getCurrentLat(), p.getLatitude());
            double homeLng = firstNonNull(v.getHomeLng(), v.getCurrentLng(), p.getLongitude());
            redisTemplate.opsForHash().putAll(stateKey, Map.of(
                    "homeLat", String.valueOf(homeLat), "homeLng", String.valueOf(homeLng),
                    "ownerId", v.getOwnerId().toString(),
                    "lastLat", String.valueOf(p.getLatitude()), "lastLng", String.valueOf(p.getLongitude())));
            redisTemplate.expire(stateKey, 7, TimeUnit.DAYS);
            redisTemplate.opsForZSet().add(LAST_MOVED_KEY, vehicleId, now);
            state = redisTemplate.opsForHash().entries(stateKey);
        }

        double homeLat = Double.parseDouble(state.get("homeLat").toString());
        double homeLng = Double.parseDouble(state.get("homeLng").toString());
        double lastLat = Double.parseDouble(state.get("lastLat").toString());
        double lastLng = Double.parseDouble(state.get("lastLng").toString());
        String ownerId = state.get("ownerId").toString();

        if (haversine(p.getLatitude(), p.getLongitude(), lastLat, lastLng) > NOISE_THRESHOLD_KM) {
            redisTemplate.opsForHash().putAll(stateKey, Map.of(
                    "lastLat", String.valueOf(p.getLatitude()), "lastLng", String.valueOf(p.getLongitude())));
            redisTemplate.opsForZSet().add(LAST_MOVED_KEY, vehicleId, now);
        } else if (redisTemplate.opsForZSet().score(LAST_MOVED_KEY, vehicleId) == null) {
            redisTemplate.opsForZSet().add(LAST_MOVED_KEY, vehicleId, now);
        }

        double fromHome = haversine(p.getLatitude(), p.getLongitude(), homeLat, homeLng);
        if (fromHome > MAX_DISTANCE_KM) {
            alertWithCooldown(vehicleId, ownerId, String.format(
                    "Cảnh báo: Xe đã di chuyển cách vị trí gốc %.2f km (vượt ngưỡng %.0f km).", fromHome, MAX_DISTANCE_KM));
        }
    }

    /** Periodic job: rented vehicles that have not moved (or not reported) for {@link #MAX_STILL}. */
    public int checkStationaryVehicles() {
        long cutoff = System.currentTimeMillis() - MAX_STILL.toMillis();
        Set<String> stale = redisTemplate.opsForZSet().rangeByScore(LAST_MOVED_KEY, Double.NEGATIVE_INFINITY, cutoff);
        if (stale == null || stale.isEmpty()) {
            return 0;
        }
        List<UUID> ids = stale.stream().map(UUID::fromString).toList();
        int alerts = 0;
        for (Vehicle v : vehicleRepository.findAllById(ids)) {
            if (v.getStatus() != VehicleStatus.RENTED) {
                continue; // a parked, available vehicle is expected to stand still
            }
            String vehicleId = v.getId().toString();
            Double lastMoved = redisTemplate.opsForZSet().score(LAST_MOVED_KEY, vehicleId);
            if (lastMoved == null) {
                continue;
            }
            String episode = String.valueOf(lastMoved.longValue());
            String notifiedKey = STATIONARY_NOTIFIED_PREFIX + vehicleId;
            if (episode.equals(redisTemplate.opsForValue().get(notifiedKey))) {
                continue; // already alerted for this stationary episode
            }
            long hours = Duration.ofMillis(System.currentTimeMillis() - lastMoved.longValue()).toHours();
            alert(vehicleId, v.getOwnerId(), String.format(
                    "Cảnh báo: Xe đang cho thuê không di chuyển hoặc mất tín hiệu trong hơn %d tiếng.", hours));
            redisTemplate.opsForValue().set(notifiedKey, episode, 7, TimeUnit.DAYS);
            alerts++;
        }
        return alerts;
    }

    private void alertWithCooldown(String vehicleId, String ownerId, String message) {
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(COOLDOWN_KEY_PREFIX + vehicleId, "1", COOLDOWN_MINUTES, TimeUnit.MINUTES);
        if (Boolean.TRUE.equals(first)) {
            alert(vehicleId, UUID.fromString(ownerId), message);
        }
    }

    private void alert(String vehicleId, UUID ownerId, String message) {
        log.warn("THEFT ALERT for vehicle {}: {}", vehicleId, message);
        notificationService.createNotification(ownerId, "CẢNH BÁO AN NINH XE", message, "THEFT_ALERT", vehicleId);
        messagingTemplate.convertAndSend("/topic/owner/" + ownerId + "/alerts",
                (Object) Map.of("vehicleId", vehicleId, "message", message, "type", "THEFT_ALERT"));
    }

    private static double firstNonNull(Double... values) {
        for (Double v : values) {
            if (v != null) {
                return v;
            }
        }
        throw new IllegalStateException("no coordinate");
    }

    static double haversine(double lat1, double lon1, double lat2, double lon2) {
        final int r = 6371;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
