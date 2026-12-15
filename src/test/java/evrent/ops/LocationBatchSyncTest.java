package evrent.ops;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.repository.RentalTrackingRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import evrent.util.LocationBatchSyncTask;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.Point;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P6-3: snapshots are stored against the real ACTIVE rental; idle or silent vehicles are skipped. */
class LocationBatchSyncTest extends AbstractIntegrationTest {

    @Autowired LocationBatchSyncTask task;
    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired RentalTrackingRepository trackingRepository;

    private void report(Vehicle v, long ageMs) {
        stringRedisTemplate.opsForGeo().add("vehicle:geo:current", new Point(105.85, 21.03), v.getId().toString());
        stringRedisTemplate.opsForHash().put("vehicle:meta:" + v.getId(), "speedKmh", "42.5");
        stringRedisTemplate.opsForHash().put("vehicle:meta:" + v.getId(), "updatedAtMs",
                String.valueOf(System.currentTimeMillis() - ageMs));
    }

    @Test
    void recordsOnlyVehiclesOnAnActiveRentalWithFreshPositions() {
        Profile owner = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        Vehicle onTrip = data.createVehicle(owner, VehicleType.CAR);
        Vehicle idle = data.createVehicle(owner, VehicleType.CAR);
        Vehicle silent = data.createVehicle(owner, VehicleType.CAR);
        Rental active = data.createRental(renter, onTrip, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(3), RentalStatus.ACTIVE);
        Rental silentRental = data.createRental(renter, silent, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(3), RentalStatus.ACTIVE);
        report(onTrip, 1_000);
        report(idle, 1_000);
        report(silent, 3_600_000);

        task.syncLocationsToDB();

        var rows = trackingRepository.findByRentalIdOrderByRecordedAtDesc(active.getId());
        assertEquals(1, rows.size());
        assertEquals(onTrip.getId(), rows.get(0).getVehicleId());
        assertEquals(42.5, rows.get(0).getSpeedKmh());
        assertTrue(trackingRepository.findByRentalIdOrderByRecordedAtDesc(silentRental.getId()).isEmpty());
        assertTrue(trackingRepository.findByRentalIdOrderByRecordedAtDesc(idle.getId()).isEmpty(),
                "no placeholder rows keyed by vehicle id");
    }
}
