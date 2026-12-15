package evrent.service.impl;

import evrent.domain.RentalScheduling;
import evrent.entity.Rental;
import evrent.repository.RentalRepository;
import evrent.service.VehicleSlotReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Redis fast path for slot reservation. The database constraint ex_rentals_no_overlap (V4) is the
 * source of truth: when Redis is unavailable or stale, the booking still goes through the DB check.
 *
 * Each ZSET member is "id:start:end:gap" (epoch seconds, wall-clock time read as UTC) and its score is
 * end + gap, i.e. the moment the slot stops blocking the vehicle, so expired slots can be pruned by score.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleSlotReservationServiceImpl implements VehicleSlotReservationService {

    private final StringRedisTemplate redisTemplate;
    private final RentalRepository rentalRepository;

    private static final String SLOTS_KEY_PREFIX = "vehicle:slots:";
    /** Short TTL: the cache is rebuilt from the database at least once an hour. */
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    private static final String RESERVE_LUA =
            "local reqStart = tonumber(ARGV[1]); " +
            "local reqEnd = tonumber(ARGV[2]); " +
            "local gap = tonumber(ARGV[3]); " +
            "local rentalId = ARGV[4]; " +
            "local nowEpoch = tonumber(ARGV[5]); " +
            "local ttl = tonumber(ARGV[6]); " +
            "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', nowEpoch); " +
            "local slots = redis.call('ZRANGE', KEYS[1], 0, -1); " +
            "for _, slotStr in ipairs(slots) do " +
            "    local sId, sStart, sEnd, sGap = string.match(slotStr, '([^:]+):(%d+):(%d+):(%d+)'); " +
            "    if sStart and sId ~= rentalId then " +
            "        local g = math.max(gap, tonumber(sGap)); " +
            "        if (reqStart < tonumber(sEnd) + g) and (reqEnd + g > tonumber(sStart)) then " +
            "            return {0, slotStr}; " +
            "        end; " +
            "    end; " +
            "end; " +
            "local newMember = rentalId .. ':' .. reqStart .. ':' .. reqEnd .. ':' .. gap; " +
            "redis.call('ZADD', KEYS[1], reqEnd + gap, newMember); " +
            "redis.call('EXPIRE', KEYS[1], ttl); " +
            "return {1, newMember};";

    private static final String RELEASE_LUA =
            "local prefix = ARGV[1] .. ':'; " +
            "local slots = redis.call('ZRANGE', KEYS[1], 0, -1); " +
            "for _, slotStr in ipairs(slots) do " +
            "    if string.sub(slotStr, 1, string.len(prefix)) == prefix then " +
            "        redis.call('ZREM', KEYS[1], slotStr); " +
            "    end; " +
            "end; " +
            "return 1;";

    @SuppressWarnings("rawtypes") // Redis scripts return a raw List; elements are read as Long
    private final DefaultRedisScript<List> reserveScript = new DefaultRedisScript<>(RESERVE_LUA, List.class);
    private final DefaultRedisScript<Long> releaseScript = new DefaultRedisScript<>(RELEASE_LUA, Long.class);

    @Override
    public boolean tryReserveSlot(UUID vehicleId, UUID rentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes) {
        String key = key(vehicleId);
        try {
            ensureSlotsLoaded(vehicleId, key);
            List<?> result = redisTemplate.execute(
                    reserveScript,
                    Collections.singletonList(key),
                    String.valueOf(epoch(startTime)),
                    String.valueOf(epoch(endTime)),
                    String.valueOf(gapMinutes * 60),
                    rentalId.toString(),
                    String.valueOf(epoch(LocalDateTime.now())),
                    String.valueOf(CACHE_TTL.toSeconds()));
            if (result == null || result.isEmpty()) {
                return true; // no answer from Redis: defer to the database
            }
            boolean reserved = ((Number) result.get(0)).longValue() == 1;
            if (!reserved) {
                log.warn("[SlotCache] Conflict for vehicle {} with slot {}", vehicleId, result.size() > 1 ? result.get(1) : "?");
            }
            return reserved;
        } catch (DataAccessException ex) {
            log.warn("[SlotCache] Redis unavailable, relying on database constraint: {}", ex.getMessage());
            return true;
        }
    }

    @Override
    public void confirmSlot(UUID vehicleId, UUID reservationId, UUID confirmedRentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes) {
        if (vehicleId == null || reservationId == null || confirmedRentalId == null) return;
        String key = key(vehicleId);
        try {
            release(key, reservationId);
            if (!reservationId.equals(confirmedRentalId)) {
                release(key, confirmedRentalId);
            }
            long gap = gapMinutes * 60;
            redisTemplate.opsForZSet().add(key, member(confirmedRentalId, startTime, endTime, gap), epoch(endTime) + gap);
            redisTemplate.expire(key, CACHE_TTL);
        } catch (DataAccessException ex) {
            log.warn("[SlotCache] Could not confirm slot for vehicle {}: {}", vehicleId, ex.getMessage());
        }
    }

    @Override
    public void releaseSlot(UUID vehicleId, UUID rentalId) {
        if (vehicleId == null || rentalId == null) return;
        try {
            release(key(vehicleId), rentalId);
        } catch (DataAccessException ex) {
            // Stale entries only cause false conflicts until the cache TTL expires; drop the key to be safe.
            log.warn("[SlotCache] Could not release slot for vehicle {}: {}", vehicleId, ex.getMessage());
        }
    }

    @Override
    public void syncSlotsFromDb(UUID vehicleId) {
        String key = key(vehicleId);
        try {
            redisTemplate.delete(key);
            loadSlotsFromDb(vehicleId, key);
        } catch (DataAccessException ex) {
            log.warn("[SlotCache] Could not sync vehicle {}: {}", vehicleId, ex.getMessage());
        }
    }

    private void release(String key, UUID rentalId) {
        redisTemplate.execute(releaseScript, Collections.singletonList(key), rentalId.toString());
    }

    private void ensureSlotsLoaded(UUID vehicleId, String key) {
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            loadSlotsFromDb(vehicleId, key);
        }
    }

    /** Idempotent: concurrent loads write identical members, and the DB constraint covers any race. */
    private void loadSlotsFromDb(UUID vehicleId, String key) {
        List<Rental> holding = rentalRepository.findByVehicleIdAndStatusIn(vehicleId, RentalScheduling.SLOT_HOLDING_STATUSES);
        long now = epoch(LocalDateTime.now());
        for (Rental r : holding) {
            long gap = r.getBufferMinutes() == null ? 0 : r.getBufferMinutes() * 60L;
            long blockEnd = epoch(r.getEndTime()) + gap;
            if (blockEnd > now) {
                redisTemplate.opsForZSet().add(key, member(r.getId(), r.getStartTime(), r.getEndTime(), gap), blockEnd);
            }
        }
        redisTemplate.expire(key, CACHE_TTL);
        log.debug("[SlotCache] Loaded {} slots for vehicle {}", holding.size(), vehicleId);
    }

    private static String key(UUID vehicleId) {
        return SLOTS_KEY_PREFIX + vehicleId;
    }

    private static String member(UUID id, LocalDateTime start, LocalDateTime end, long gapSeconds) {
        return id + ":" + epoch(start) + ":" + epoch(end) + ":" + gapSeconds;
    }

    /** Wall-clock LocalDateTime (Asia/Ho_Chi_Minh) read as UTC: consistent for every value compared here. */
    private static long epoch(LocalDateTime t) {
        return t.toEpochSecond(ZoneOffset.UTC);
    }
}
