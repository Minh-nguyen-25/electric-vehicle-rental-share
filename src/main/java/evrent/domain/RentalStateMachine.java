package evrent.domain;

import evrent.enums.RentalStatus;
import evrent.exception.ConflictException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static evrent.enums.RentalStatus.*;

/**
 * Single source of truth for legal rental status transitions.
 * Legacy PENDING is treated as PENDING_APPROVAL when used as a source state;
 * nothing may transition to PENDING.
 */
public final class RentalStateMachine {

    private static final Map<RentalStatus, Set<RentalStatus>> TRANSITIONS = new EnumMap<>(RentalStatus.class);

    static {
        Set<RentalStatus> fromPending = EnumSet.of(APPROVED, REJECTED, CANCELLED);
        TRANSITIONS.put(PENDING_APPROVAL, fromPending);
        TRANSITIONS.put(PENDING, fromPending);
        TRANSITIONS.put(APPROVED, EnumSet.of(AWAITING_PAYMENT, ACTIVE, CANCELLED));
        TRANSITIONS.put(AWAITING_PAYMENT, EnumSet.of(ACTIVE, CANCELLED));
        TRANSITIONS.put(ACTIVE, EnumSet.of(COMPLETED));
        TRANSITIONS.put(COMPLETED, EnumSet.noneOf(RentalStatus.class));
        TRANSITIONS.put(CANCELLED, EnumSet.noneOf(RentalStatus.class));
        TRANSITIONS.put(REJECTED, EnumSet.noneOf(RentalStatus.class));
    }

    private RentalStateMachine() {
    }

    public static boolean canTransition(RentalStatus from, RentalStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static void assertTransition(RentalStatus from, RentalStatus to) {
        if (!canTransition(from, to)) {
            throw new ConflictException("Không thể chuyển đơn thuê từ trạng thái " + from + " sang " + to + ".");
        }
    }
}
