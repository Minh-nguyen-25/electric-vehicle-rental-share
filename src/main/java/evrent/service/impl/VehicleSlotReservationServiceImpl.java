package evrent.service.impl;

import evrent.entity.Rental;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import evrent.service.VehicleSlotReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleSlotReservationServiceImpl implements VehicleSlotReservationService {

    private final StringRedisTemplate redisTemplate;
    private final RentalRepository rentalRepository;
    private final VehicleRepository vehicleRepository;

    private static final String SLOTS_KEY_PREFIX = "vehicle:slots:";

    // Lua Script kiểm tra va chạm thời gian và giữ chỗ nguyên tử
    private static final String RESERVE_LUA =
            "local reqStart = tonumber(ARGV[1]); " +
            "local reqEnd = tonumber(ARGV[2]); " +
            "local gap = tonumber(ARGV[3]); " +
            "local rentalId = ARGV[4]; " +
            "local nowEpoch = tonumber(ARGV[5]); " +
            "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', nowEpoch - 86400); " +
            "local slots = redis.call('ZRANGE', KEYS[1], 0, -1); " +
            "for _, slotStr in ipairs(slots) do " +
            "    local sId, sStart, sEnd, sGap = string.match(slotStr, '([^:]+):(%d+):(%d+):(%d+)'); " +
            "    if sStart and sEnd and sId ~= rentalId then " +
            "        local slotStart = tonumber(sStart) - tonumber(sGap or 0); " +
            "        local slotEnd = tonumber(sEnd) + tonumber(sGap or 0); " +
            "        local reqStartWithGap = reqStart - gap; " +
            "        local reqEndWithGap = reqEnd + gap; " +
            "        if (reqStartWithGap < slotEnd) and (reqEndWithGap > slotStart) then " +
            "            return {0, slotStr}; " +
            "        end; " +
            "    end; " +
            "end; " +
            "local newMember = rentalId .. ':' .. reqStart .. ':' .. reqEnd .. ':' .. gap; " +
            "redis.call('ZADD', KEYS[1], reqStart, newMember); " +
            "redis.call('EXPIRE', KEYS[1], 86400 * 30); " +
            "return {1, newMember};";

    // Lua Script giải phóng slot
    private static final String RELEASE_LUA =
            "local rentalId = ARGV[1]; " +
            "local slots = redis.call('ZRANGE', KEYS[1], 0, -1); " +
            "for _, slotStr in ipairs(slots) do " +
            "    local sId = string.match(slotStr, '([^:]+):'); " +
            "    if sId == rentalId then " +
            "        redis.call('ZREM', KEYS[1], slotStr); " +
            "    end; " +
            "end; " +
            "return 1;";

    private final DefaultRedisScript<List> reserveScript =
            new DefaultRedisScript<>(RESERVE_LUA, List.class);

    private final DefaultRedisScript<Long> releaseScript =
            new DefaultRedisScript<>(RELEASE_LUA, Long.class);

    @Override
    public boolean tryReserveSlot(UUID vehicleId, UUID rentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes) {
        String key = SLOTS_KEY_PREFIX + vehicleId.toString();

        // Đảm bảo dữ liệu đã được nạp từ DB lên Redis nếu key chưa tồn tại (Cache Warmup)
        ensureSlotsLoaded(vehicleId, key);

        long reqStart = startTime.toEpochSecond(ZoneOffset.UTC);
        long reqEnd = endTime.toEpochSecond(ZoneOffset.UTC);
        long gapSeconds = gapMinutes * 60;
        long nowEpoch = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC);

        List<Object> result = redisTemplate.execute(
                reserveScript,
                Collections.singletonList(key),
                String.valueOf(reqStart),
                String.valueOf(reqEnd),
                String.valueOf(gapSeconds),
                rentalId.toString(),
                String.valueOf(nowEpoch)
        );

        if (result != null && !result.isEmpty()) {
            Long status = ((Number) result.get(0)).longValue();
            if (status == 1) {
                log.info("[AtomicReservation] Reserved slot for vehicle {} - rentalId {}", vehicleId, rentalId);
                return true;
            } else {
                log.warn("[AtomicReservation] Conflict detected on Redis for vehicle {} with slot {}", vehicleId, result.size() > 1 ? result.get(1) : "unknown");
                return false;
            }
        }
        return false;
    }

    @Override
    public void confirmSlot(UUID vehicleId, UUID reservationId, UUID confirmedRentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes) {
        if (vehicleId == null || reservationId == null || confirmedRentalId == null) return;
        String key = SLOTS_KEY_PREFIX + vehicleId.toString();
        releaseSlot(vehicleId, reservationId);
        long sStart = startTime.toEpochSecond(ZoneOffset.UTC);
        long sEnd = endTime.toEpochSecond(ZoneOffset.UTC);
        long gapSeconds = gapMinutes * 60;
        String newMember = confirmedRentalId.toString() + ":" + sStart + ":" + sEnd + ":" + gapSeconds;
        redisTemplate.opsForZSet().add(key, newMember, sStart);
        redisTemplate.expire(key, java.time.Duration.ofDays(30));
        log.info("[AtomicReservation] Confirmed slot for vehicle {} with official rentalId {}", vehicleId, confirmedRentalId);
    }

    @Override
    public void releaseSlot(UUID vehicleId, UUID rentalId) {
        if (vehicleId == null || rentalId == null) return;
        String key = SLOTS_KEY_PREFIX + vehicleId.toString();
        redisTemplate.execute(
                releaseScript,
                Collections.singletonList(key),
                rentalId.toString()
        );
        log.info("[AtomicReservation] Released slot for vehicle {} - rentalId {}", vehicleId, rentalId);
    }

    @Override
    public void syncSlotsFromDb(UUID vehicleId) {
        String key = SLOTS_KEY_PREFIX + vehicleId.toString();
        loadSlotsFromDb(vehicleId, key);
    }

    private void ensureSlotsLoaded(UUID vehicleId, String key) {
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            loadSlotsFromDb(vehicleId, key);
        }
    }

    private synchronized void loadSlotsFromDb(UUID vehicleId, String key) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return;
        }

        List<Rental> activeRentals = rentalRepository.findByVehicleIdAndStatusIn(
                vehicleId,
                List.of(RentalStatus.AWAITING_PAYMENT, RentalStatus.PENDING_APPROVAL, RentalStatus.APPROVED, RentalStatus.ACTIVE)
        );

        long defaultGapMinutes = vehicleRepository.findById(vehicleId)
                .map(v -> v.getVehicleType() == VehicleType.CAR ? 120L : 30L)
                .orElse(30L);

        for (Rental r : activeRentals) {
            long sStart = r.getStartTime().toEpochSecond(ZoneOffset.UTC);
            long sEnd = r.getEndTime().toEpochSecond(ZoneOffset.UTC);
            long gap = defaultGapMinutes * 60;
            String member = r.getId().toString() + ":" + sStart + ":" + sEnd + ":" + gap;
            redisTemplate.opsForZSet().add(key, member, sStart);
        }
        redisTemplate.expire(key, java.time.Duration.ofDays(30));
        log.info("[AtomicReservation] Loaded {} active slots from DB into Redis for vehicle {}", activeRentals.size(), vehicleId);
    }
}
