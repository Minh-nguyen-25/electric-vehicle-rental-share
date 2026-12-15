package evrent.dto.response;

import evrent.entity.Payment;

public record RentalBookingResponse(RentalResponse rental, Payment payment) {
}
