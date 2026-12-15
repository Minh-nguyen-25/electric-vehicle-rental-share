package evrent.service;

import evrent.entity.RentalTracking;

import java.util.List;
import java.util.UUID;

/** Position history of a rental (manual telemetry from the owner, replay for renter/owner/admin). */
public interface RentalTrackingService {
    RentalTracking recordTrackingData(UUID rentalId, Double lat, Double lng, Double speed, Integer batteryPercent);

    List<RentalTracking> getTrackingByRentalId(UUID rentalId);
}
