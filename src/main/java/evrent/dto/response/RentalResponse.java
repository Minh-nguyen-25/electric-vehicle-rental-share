package evrent.dto.response;

import evrent.enums.RentalStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** Rental as seen by its renter, its owner or an admin; the parties are summaries only. */
public record RentalResponse(
        UUID id,
        UUID userId,
        ProfileSummaryResponse renter,
        UUID vehicleId,
        UUID ownerId,
        ProfileSummaryResponse owner,
        VehicleResponse vehicle,
        LocalDateTime startTime,
        LocalDateTime endTime,
        LocalDateTime actualReturnTime,
        String pickupLocation,
        String returnLocation,
        Long totalAmount,
        Long depositAmount,
        Long lateFee,
        String couponCode,
        Long discountAmount,
        RentalStatus status,
        String notes,
        UUID reviewId,
        LocalDateTime awaitingPaymentSince,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
