package evrent.ops;

import evrent.dto.LocationTrackingResponse;
import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.repository.NotificationRepository;
import evrent.repository.VehicleRepository;
import evrent.service.TheftAlertService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** P6-4: far-from-home on each position (with cooldown); stationary-while-rented by the periodic job. */
class TheftAlertServiceTest extends AbstractIntegrationTest {

    @Autowired TheftAlertService service;
    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired NotificationRepository notificationRepository;

    private long alertsFor(Profile owner) {
        return notificationRepository.findAll().stream()
                .filter(n -> owner.getId().equals(n.getUserId()) && "THEFT_ALERT".equals(n.getType())).count();
    }

    private Vehicle vehicleAtHanoi(Profile owner, VehicleStatus status) {
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        v.setHomeLat(21.03);
        v.setHomeLng(105.85);
        v.setStatus(status);
        return vehicleRepository.save(v);
    }

    private void position(Vehicle v, double lat, double lng, Instant at) {
        service.evaluate(LocationTrackingResponse.builder().vehicleId(v.getId()).latitude(lat).longitude(lng).timestamp(at).build());
    }

    @Test
    void farFromHomeAlertsOnceWithinCooldown() {
        Profile owner = auth.createVerifiedOwner();
        Vehicle v = vehicleAtHanoi(owner, VehicleStatus.RENTED);
        position(v, 21.03, 105.85, Instant.now());
        position(v, 10.82, 106.63, Instant.now()); // Ho Chi Minh City, ~1100 km
        position(v, 10.83, 106.64, Instant.now());
        assertEquals(1, alertsFor(owner));
    }

    @Test
    void stationaryRentedVehicleAlertsOncePerEpisodeButParkedOneDoesNot() {
        Profile owner = auth.createVerifiedOwner();
        Vehicle rented = vehicleAtHanoi(owner, VehicleStatus.RENTED);
        Vehicle parked = vehicleAtHanoi(owner, VehicleStatus.AVAILABLE);
        Instant elevenHoursAgo = Instant.now().minus(Duration.ofHours(11));
        position(rented, 21.03, 105.85, elevenHoursAgo);
        position(parked, 21.03, 105.85, elevenHoursAgo);

        service.checkStationaryVehicles();
        service.checkStationaryVehicles();
        assertEquals(1, alertsFor(owner));
    }
}
