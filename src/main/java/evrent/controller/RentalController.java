package evrent.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import evrent.dto.ApproveRentalRequest;
import evrent.dto.ApiResponse;
import evrent.dto.CreateRentalRequest;
import evrent.dto.UpdateRentalRequest;
import evrent.dto.CancelRentalRequest;
import evrent.entity.Rental;
import evrent.entity.RentalTracking;
import evrent.enums.RentalStatus;
import evrent.service.RentalService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/rentals")
@RequiredArgsConstructor
public class RentalController {

    private final RentalService rentalService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Rental>>> getAllRentals(
            @RequestParam(required = false) UUID userId) {
        List<Rental> rentals = (userId != null)
                ? rentalService.getRentalsByUserId(userId)
                : rentalService.getAllRentals();
        return ResponseEntity.ok(ApiResponse.success(rentals));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<Rental>>> getMyRentals() {
        return ResponseEntity.ok(ApiResponse.success(rentalService.getMyRentals()));
    }

    @GetMapping("/owner")
    public ResponseEntity<ApiResponse<List<Rental>>> getOwnerRentals(
            @RequestParam(required = false) RentalStatus status) {
        return ResponseEntity.ok(ApiResponse.success(rentalService.getOwnerRentals(status)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Rental>> getRentalById(@PathVariable UUID id) {
        Rental rental = rentalService.getRentalById(id);
        return ResponseEntity.ok(ApiResponse.success(rental));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RentalService.RentalBookingResult>> createRental(
            @Valid @RequestBody CreateRentalRequest request) {
        RentalService.RentalBookingResult result = rentalService.createRental(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(result, "Yêu cầu thuê xe đã được tạo, vui lòng chờ chủ xe duyệt"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Rental>> updateRental(
            @PathVariable UUID id,
            @RequestBody UpdateRentalRequest request) {
        Rental updated = rentalService.updateRental(id, request);
        return ResponseEntity.ok(ApiResponse.success(updated, "Rental updated successfully"));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<Rental>> cancelRental(
            @PathVariable UUID id,
            @RequestBody(required = false) CancelRentalRequest request) {
        Rental cancelled = rentalService.cancelRental(id, request != null ? request : new CancelRentalRequest());
        return ResponseEntity.ok(ApiResponse.success(cancelled, "Rental cancelled successfully"));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<Rental>> approveRental(
            @PathVariable UUID id,
            @RequestBody(required = false) ApproveRentalRequest request) {
        Rental rental = rentalService.approveRental(id, request != null ? request : new ApproveRentalRequest());
        return ResponseEntity.ok(ApiResponse.success(rental, "Rental approved. User can choose payment method"));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<Rental>> rejectRental(
            @PathVariable UUID id,
            @RequestParam(required = false) String reason) {
        Rental rental = rentalService.rejectRental(id, reason);
        return ResponseEntity.ok(ApiResponse.success(rental, "Rental rejected"));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<Rental>> updateRentalStatus(
            @PathVariable UUID id,
            @RequestParam RentalStatus status) {
        Rental updated = rentalService.updateRentalStatus(id, status);
        return ResponseEntity.ok(ApiResponse.success(updated, "Rental status updated"));
    }

    @PostMapping("/{id}/telemetry")
    public ResponseEntity<ApiResponse<RentalTracking>> recordTelemetry(
            @PathVariable UUID id,
            @RequestParam Double lat,
            @RequestParam Double lng,
            @RequestParam(required = false, defaultValue = "35.0") Double speed,
            @RequestParam(required = false, defaultValue = "85") Integer batteryPercent) {
        RentalTracking tracking = rentalService.recordTrackingData(id, lat, lng, speed, batteryPercent);
        return ResponseEntity.ok(ApiResponse.success(tracking, "Tracking recorded"));
    }

    @GetMapping("/{id}/tracking")
    public ResponseEntity<ApiResponse<List<RentalTracking>>> getRentalTracking(@PathVariable UUID id) {
        List<RentalTracking> tracking = rentalService.getTrackingByRentalId(id);
        return ResponseEntity.ok(ApiResponse.success(tracking));
    }

    @PostMapping("/{id}/payment-done")
    public ResponseEntity<ApiResponse<Void>> notifyPaymentDone(@PathVariable UUID id) {
        rentalService.notifyPaymentDone(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Thông báo đã thanh toán thành công"));
    }

    @PostMapping("/{id}/confirm-payment")
    public ResponseEntity<ApiResponse<Void>> confirmPayment(
            @PathVariable UUID id,
            @RequestBody java.util.Map<String, String> request) {
        String orderCode = request.get("orderCode");
        rentalService.confirmPayment(id, orderCode);
        return ResponseEntity.ok(ApiResponse.success(null, "Xác nhận thanh toán thành công"));
    }

    @PostMapping("/{id}/return")
    public ResponseEntity<ApiResponse<Rental>> returnVehicle(@PathVariable UUID id) {
        Rental returnedRental = rentalService.returnVehicle(id);
        return ResponseEntity.ok(ApiResponse.success(returnedRental, "Trả xe thành công"));
    }

    @GetMapping("/vehicle/{vehicleId}/booked-slots")
    public ResponseEntity<ApiResponse<List<RentalService.BookedSlot>>> getBookedSlots(@PathVariable UUID vehicleId) {
        List<RentalService.BookedSlot> slots = rentalService.getBookedSlots(vehicleId);
        return ResponseEntity.ok(ApiResponse.success(slots));
    }
}
