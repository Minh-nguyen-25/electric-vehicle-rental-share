package evrent.domain;

import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;

import java.util.List;

/** Booking rules shared by the service layer, the Redis fast path and the database constraint (V4). */
public final class RentalScheduling {

    /** Statuses that hold a vehicle's time slot. Must match ex_rentals_no_overlap in V4. */
    public static final List<RentalStatus> SLOT_HOLDING_STATUSES = List.of(
            RentalStatus.PENDING_APPROVAL, RentalStatus.AWAITING_PAYMENT, RentalStatus.APPROVED, RentalStatus.ACTIVE);

    private RentalScheduling() {
    }

    /** Preparation buffer kept free after each rental: 120 minutes for cars, 30 for others. */
    public static int bufferMinutes(VehicleType type) {
        return type == VehicleType.CAR ? 120 : 30;
    }
}
