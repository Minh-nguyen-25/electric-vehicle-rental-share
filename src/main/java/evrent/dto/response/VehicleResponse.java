package evrent.dto.response;

import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Vehicle as seen by the caller. frameNumber/engineNumber are only filled for the owner or an admin;
 * the live position of a RENTED vehicle is hidden from everyone else (see ResponseMapper).
 */
public record VehicleResponse(
        UUID id,
        UUID ownerId,
        ProfileSummaryResponse owner,
        String brand,
        String model,
        VehicleType vehicleType,
        Integer year,
        Integer seats,
        String frameNumber,
        String engineNumber,
        String plateNumber,
        Double batteryCapacity,
        Integer rangeKm,
        Long dailyRate,
        Long hourlyRate,
        VehicleStatus status,
        String conditionNotes,
        String description,
        String pickupAddress,
        String imageUrl,
        List<String> images,
        Double currentLat,
        Double currentLng,
        Double homeLat,
        Double homeLng,
        Double distanceKm,
        LocalDateTime currentLocationUpdatedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
