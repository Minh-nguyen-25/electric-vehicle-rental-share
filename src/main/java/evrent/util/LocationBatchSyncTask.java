package evrent.util;

import evrent.entity.Rental;
import evrent.entity.RentalTracking;
import evrent.enums.RentalStatus;
import evrent.repository.RentalRepository;
import evrent.repository.RentalTrackingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Periodic snapshot of live vehicle positions (Redis GEO) into rental_tracking for trip replay.
 * Only vehicles that are on an ACTIVE rental and reported recently are recorded, each against its
 * real rental id. Scheduled from {@link evrent.config.ScheduledJobs}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocationBatchSyncTask {

    private static final String GEO_KEY = "vehicle:geo:current";
    private static final String META_KEY_PREFIX = "vehicle:meta:";

    private final RedisTemplate<String, String> redisTemplate;
    private final RentalTrackingRepository rentalTrackingRepository;
    private final RentalRepository rentalRepository;

    /** Positions older than this are not recorded again (the vehicle stopped reporting). */
    @Value("${app.tracking.max-position-age-ms:600000}")
    private long maxPositionAgeMs = 600_000;

    @Transactional
    public int syncLocationsToDB() {
        Set<String> members = redisTemplate.opsForZSet().range(GEO_KEY, 0, -1);
        if (members == null || members.isEmpty()) {
            return 0;
        }
        Map<UUID, String> vehicles = new HashMap<>();
        for (String member : members) {
            try {
                vehicles.put(UUID.fromString(member), member);
            } catch (IllegalArgumentException ignored) {
                log.warn("[Tracking Batch] Ignoring malformed GEO member {}", member);
            }
        }
        Map<UUID, UUID> activeRentalByVehicle = rentalRepository
                .findByVehicleIdInAndStatus(vehicles.keySet(), RentalStatus.ACTIVE).stream()
                .collect(Collectors.toMap(Rental::getVehicleId, Rental::getId, (a, b) -> a));
        if (activeRentalByVehicle.isEmpty()) {
            return 0;
        }

        long now = System.currentTimeMillis();
        LocalDateTime recordedAt = LocalDateTime.now();
        List<String> ids = activeRentalByVehicle.keySet().stream().map(vehicles::get).toList();
        List<Point> positions = redisTemplate.opsForGeo().position(GEO_KEY, ids.toArray(String[]::new));
        List<RentalTracking> batch = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            Point point = positions != null && i < positions.size() ? positions.get(i) : null;
            if (point == null) {
                continue;
            }
            String vehicleId = ids.get(i);
            Map<Object, Object> meta = redisTemplate.opsForHash().entries(META_KEY_PREFIX + vehicleId);
            Long updatedAt = parse(meta.get("updatedAtMs"), Long::parseLong);
            if (updatedAt != null && now - updatedAt > maxPositionAgeMs) {
                continue;
            }
            UUID vid = UUID.fromString(vehicleId);
            batch.add(RentalTracking.builder()
                    .vehicleId(vid)
                    .rentalId(activeRentalByVehicle.get(vid))
                    .lat(point.getY())
                    .lng(point.getX())
                    .speedKmh(parse(meta.get("speedKmh"), Double::parseDouble))
                    .batteryPercent(parse(meta.get("batteryPercent"), Integer::parseInt))
                    .recordedAt(recordedAt)
                    .build());
        }
        rentalTrackingRepository.saveAll(batch);
        if (!batch.isEmpty()) {
            log.info("[Tracking Batch] Recorded {} positions", batch.size());
        }
        return batch.size();
    }

    private static <T> T parse(Object raw, Function<String, T> parser) {
        if (raw == null) {
            return null;
        }
        try {
            return parser.apply(raw.toString());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
