package evrent.dto.response;

import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;
import evrent.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Maps entities to API responses according to who is asking. */
@Component
@RequiredArgsConstructor
public class ResponseMapper {

    private final SecurityUtils securityUtils;

    public VehicleResponse vehicle(Vehicle v) {
        if (v == null) {
            return null;
        }
        boolean privileged = isAdminOr(v.getOwnerId());
        boolean hideLivePosition = !privileged && v.getStatus() == VehicleStatus.RENTED;
        return new VehicleResponse(v.getId(), v.getOwnerId(), ProfileSummaryResponse.from(v.getOwner()),
                v.getBrand(), v.getModel(), v.getVehicleType(), v.getYear(), v.getSeats(),
                privileged ? v.getFrameNumber() : null,
                privileged ? v.getEngineNumber() : null,
                v.getPlateNumber(), v.getBatteryCapacity(), v.getRangeKm(), v.getDailyRate(), v.getHourlyRate(),
                v.getStatus(), v.getConditionNotes(), v.getDescription(), v.getPickupAddress(), v.getImageUrl(),
                v.getImages() == null ? List.of() : List.copyOf(v.getImages()),
                hideLivePosition ? null : v.getCurrentLat(),
                hideLivePosition ? null : v.getCurrentLng(),
                v.getHomeLat(), v.getHomeLng(), v.getDistanceKm(),
                hideLivePosition ? null : v.getCurrentLocationUpdatedAt(),
                v.getCreatedAt(), v.getUpdatedAt());
    }

    public List<VehicleResponse> vehicles(List<Vehicle> list) {
        return list.stream().map(this::vehicle).toList();
    }

    public RentalResponse rental(Rental r) {
        if (r == null) {
            return null;
        }
        return new RentalResponse(r.getId(), r.getUserId(), ProfileSummaryResponse.from(r.getRenter()),
                r.getVehicleId(), r.getOwnerId(), ProfileSummaryResponse.from(r.getOwner()), vehicle(r.getVehicle()),
                r.getStartTime(), r.getEndTime(), r.getActualReturnTime(), r.getPickupLocation(), r.getReturnLocation(),
                r.getTotalAmount(), r.getDepositAmount(), r.getLateFee(), r.getCouponCode(), r.getDiscountAmount(),
                r.getStatus(), r.getNotes(), r.getReviewId(), r.getAwaitingPaymentSince(), r.getCreatedAt(), r.getUpdatedAt());
    }

    public List<RentalResponse> rentals(List<Rental> list) {
        return list.stream().map(this::rental).toList();
    }

    private boolean isAdminOr(UUID ownerId) {
        if (securityUtils.isAdmin()) {
            return true;
        }
        try {
            return ownerId != null && ownerId.equals(securityUtils.currentProfileId());
        } catch (AccessDeniedException anonymous) {
            return false;
        }
    }
}
