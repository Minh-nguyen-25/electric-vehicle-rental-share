package evrent.controller;

import jakarta.validation.Valid;

import evrent.dto.TripBookingRequestDTO;
import evrent.dto.TripBookingResponseDTO;
import evrent.service.TripBookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trip-bookings")
@RequiredArgsConstructor
public class TripBookingController {

    private final TripBookingService bookingService;

    @PostMapping("/request")
    public ResponseEntity<TripBookingResponseDTO> createBookingRequest(@Valid @RequestBody TripBookingRequestDTO request) {
        return ResponseEntity.ok(bookingService.createBookingRequest(request));
    }

    @PostMapping("/{bookingId}/accept")
    public ResponseEntity<TripBookingResponseDTO> acceptBooking(
            @PathVariable UUID bookingId,
            @RequestParam(required = false) UUID conversationId) {
        return ResponseEntity.ok(bookingService.acceptBooking(bookingId, conversationId));
    }

    @PostMapping("/{bookingId}/reject")
    public ResponseEntity<TripBookingResponseDTO> rejectBooking(
            @PathVariable UUID bookingId,
            @RequestParam(required = false) UUID conversationId) {
        return ResponseEntity.ok(bookingService.rejectBooking(bookingId, conversationId));
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<Void> cancelBooking(@PathVariable UUID bookingId) {
        bookingService.cancelBooking(bookingId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/me")
    public ResponseEntity<List<TripBookingResponseDTO>> getMyBookings() {
        return ResponseEntity.ok(bookingService.getMyBookings());
    }

    @GetMapping("/post/{postId}")
    public ResponseEntity<List<TripBookingResponseDTO>> getPostBookings(@PathVariable UUID postId) {
        return ResponseEntity.ok(bookingService.getPostBookings(postId));
    }
}
