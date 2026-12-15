package evrent.service.impl;

import evrent.entity.Rental;
import evrent.entity.RentalTracking;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.RentalRepository;
import evrent.repository.RentalTrackingRepository;
import evrent.repository.VehicleRepository;
import evrent.security.RentalAccessGuard;
import evrent.service.RentalTrackingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class RentalTrackingServiceImpl implements RentalTrackingService {

    private final RentalRepository rentalRepository;
    private final RentalTrackingRepository rentalTrackingRepository;
    private final VehicleRepository vehicleRepository;
    private final RentalAccessGuard rentalAccessGuard;

    @Override
    public RentalTracking recordTrackingData(UUID rentalId, Double lat, Double lng, Double speed, Integer batteryPercent) {
        Rental rental = findRental(rentalId);
        rentalAccessGuard.requireManager(rental);
        LocalDateTime now = LocalDateTime.now();
        vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
            vehicle.setCurrentLat(lat);
            vehicle.setCurrentLng(lng);
            vehicle.setCurrentLocationUpdatedAt(now);
            vehicleRepository.save(vehicle);
        });
        return rentalTrackingRepository.save(RentalTracking.builder()
                .rentalId(rentalId)
                .vehicleId(rental.getVehicleId())
                .lat(lat)
                .lng(lng)
                .speedKmh(speed)
                .batteryPercent(batteryPercent)
                .recordedAt(now)
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public List<RentalTracking> getTrackingByRentalId(UUID rentalId) {
        Rental rental = findRental(rentalId);
        rentalAccessGuard.requireViewer(rental);
        return rentalTrackingRepository.findByRentalIdOrderByRecordedAtDesc(rentalId);
    }

    private Rental findRental(UUID id) {
        return rentalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + id));
    }
}
