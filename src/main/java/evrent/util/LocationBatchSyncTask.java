package evrent.util;

import evrent.entity.RentalTracking;
import evrent.repository.RentalTrackingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cronjob chạy mỗi 5 phút:
 * Quét tất cả xe trong Redis GEO -> Batch Insert vào PostgreSQL (bảng rental_tracking)
 * để lưu lịch sử vị trí, phục vụ tính năng "Xem lại hành trình".
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class LocationBatchSyncTask {

    private final RedisTemplate<String, String> redisTemplate;
    private final RentalTrackingRepository rentalTrackingRepository;

    private static final String GEO_KEY = "vehicle:geo:current";
    private static final String META_KEY_PREFIX = "vehicle:meta:";

    @Scheduled(cron = "${app.tracking.batch-cron}")
    public void syncLocationsToDB() {
        log.info("[Tracking Batch] Bắt đầu đồng bộ vị trí xe từ Redis -> PostgreSQL...");

        try {
            // Lấy tất cả members trong GEO set (tất cả vehicleId đang active)
            Set<String> vehicleIds = redisTemplate.opsForZSet().range(GEO_KEY, 0, -1);
            if (vehicleIds == null || vehicleIds.isEmpty()) {
                log.info("[Tracking Batch] Không có xe nào đang tracking. Bỏ qua.");
                return;
            }

            List<RentalTracking> batch = new ArrayList<>();

            for (String vehicleIdStr : vehicleIds) {
                try {
                    // Lấy tọa độ từ Redis GEO
                    List<Point> positions = redisTemplate.opsForGeo()
                            .position(GEO_KEY, vehicleIdStr);

                    if (positions == null || positions.isEmpty() || positions.get(0) == null) continue;

                    Point point = positions.get(0);
                    double lng = point.getX();
                    double lat = point.getY();

                    // Lấy metadata (speed, battery)
                    String metaKey = META_KEY_PREFIX + vehicleIdStr;
                    Object speedObj = redisTemplate.opsForHash().get(metaKey, "speedKmh");
                    Object batteryObj = redisTemplate.opsForHash().get(metaKey, "batteryPercent");

                    Double speed = speedObj != null ? Double.parseDouble(speedObj.toString()) : 0.0;
                    Integer battery = batteryObj != null ? Integer.parseInt(batteryObj.toString()) : 100;

                    RentalTracking tracking = RentalTracking.builder()
                            .vehicleId(UUID.fromString(vehicleIdStr))
                            .rentalId(UUID.fromString(vehicleIdStr)) // placeholder - trong prod sẽ lấy rentalId thực
                            .lat(lat)
                            .lng(lng)
                            .speedKmh(speed)
                            .batteryPercent(battery)
                            .recordedAt(LocalDateTime.now())
                            .build();

                    batch.add(tracking);
                } catch (Exception e) {
                    log.warn("[Tracking Batch] Lỗi xử lý vehicle {}: {}", vehicleIdStr, e.getMessage());
                }
            }

            if (!batch.isEmpty()) {
                rentalTrackingRepository.saveAll(batch);
                log.info("[Tracking Batch] Đã lưu {} bản ghi vị trí vào PostgreSQL.", batch.size());
            }

        } catch (Exception e) {
            log.error("[Tracking Batch] Lỗi nghiêm trọng trong Cronjob: {}", e.getMessage(), e);
        }
    }
}
