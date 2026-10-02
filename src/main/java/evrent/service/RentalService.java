package evrent.service;

import evrent.dto.CreateRentalRequest;
import evrent.dto.ApproveRentalRequest;
import evrent.dto.UpdateRentalRequest;
import evrent.dto.CancelRentalRequest;
import evrent.entity.Payment;
import evrent.entity.Rental;
import evrent.entity.RentalTracking;
import evrent.enums.RentalStatus;

import java.util.List;
import java.util.UUID;

public interface RentalService {
    List<Rental> getAllRentals();
    Rental getRentalById(UUID id);
    List<Rental> getRentalsByUserId(UUID userId);
    List<Rental> getMyRentals();
    List<Rental> getOwnerRentals(RentalStatus status);
    RentalBookingResult createRental(CreateRentalRequest request);
    Rental approveRental(UUID id, ApproveRentalRequest request);
    Rental rejectRental(UUID id, String reason);
    Rental updateRentalStatus(UUID id, RentalStatus status);
    void notifyPaymentDone(UUID id);
    void confirmPayment(UUID id, String orderCode);
    Rental updateRental(UUID id, UpdateRentalRequest request);
    Rental cancelRental(UUID id, CancelRentalRequest request);
    Rental returnVehicle(UUID rentalId);
    
    // Telemetry and Tracking
    RentalTracking recordTrackingData(UUID rentalId, Double lat, Double lng, Double speed, Integer batteryPercent);
    List<RentalTracking> getTrackingByRentalId(UUID rentalId);
    List<BookedSlot> getBookedSlots(UUID vehicleId);

    record RentalBookingResult(Rental rental, Payment payment) {}
    record BookedSlot(java.time.LocalDateTime start, java.time.LocalDateTime end) {}
}
