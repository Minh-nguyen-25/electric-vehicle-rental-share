package evrent.service;

import evrent.dto.TripBookingRequestDTO;
import evrent.dto.TripBookingResponseDTO;

import java.util.List;
import java.util.UUID;

public interface TripBookingService {
    TripBookingResponseDTO createBookingRequest(TripBookingRequestDTO request);
    TripBookingResponseDTO acceptBooking(UUID bookingId, UUID conversationId);
    TripBookingResponseDTO rejectBooking(UUID bookingId, UUID conversationId);
    void cancelBooking(UUID bookingId);
    List<TripBookingResponseDTO> getMyBookings();
    List<TripBookingResponseDTO> getPostBookings(UUID postId);
}
