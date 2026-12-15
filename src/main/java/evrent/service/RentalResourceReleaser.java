package evrent.service;

import evrent.entity.Rental;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.repository.CouponRepository;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Frees what a rental held once it leaves the slot-holding states. Every terminal transition
 * (complete, cancel, reject, timeout) goes through here so nothing is forgotten on one path.
 */
@Component
@RequiredArgsConstructor
public class RentalResourceReleaser {

    private final VehicleSlotReservationService slotReservationService;
    private final VehicleRepository vehicleRepository;
    private final RentalRepository rentalRepository;
    private final CouponRepository couponRepository;

    /** Rental finished normally: free the slot and the vehicle, keep the coupon use. */
    public void onCompleted(Rental rental) {
        releaseSlotAndVehicle(rental);
    }

    /** Rental cancelled, rejected or expired: also give the coupon use back. */
    public void onVoided(Rental rental) {
        releaseSlotAndVehicle(rental);
        if (Boolean.TRUE.equals(rental.getCouponCounted()) && rental.getCouponCode() != null) {
            couponRepository.releaseUse(rental.getCouponCode());
            rental.setCouponCounted(false);
        }
    }

    private void releaseSlotAndVehicle(Rental rental) {
        slotReservationService.releaseSlot(rental.getVehicleId(), rental.getId());
        // Only a vehicle marked RENTED goes back to AVAILABLE, and only if no other rental is ACTIVE on it.
        vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
            if (vehicle.getStatus() == VehicleStatus.RENTED
                    && !rentalRepository.existsByVehicleIdAndStatusAndIdNot(vehicle.getId(), RentalStatus.ACTIVE, rental.getId())) {
                vehicle.setStatus(VehicleStatus.AVAILABLE);
                vehicleRepository.save(vehicle);
            }
        });
    }
}
