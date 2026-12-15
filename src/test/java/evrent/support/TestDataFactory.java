package evrent.support;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class TestDataFactory {

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

    private final VehicleRepository vehicleRepository;
    private final RentalRepository rentalRepository;

    public TestDataFactory(VehicleRepository vehicleRepository, RentalRepository rentalRepository) {
        this.vehicleRepository = vehicleRepository;
        this.rentalRepository = rentalRepository;
    }

    public Vehicle createVehicle(Profile owner, VehicleType type) {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        double lat = 21.028511;
        double lng = 105.804817;
        Vehicle vehicle = Vehicle.builder()
                .ownerId(owner.getId())
                .brand("VinFast")
                .model(type == VehicleType.CAR ? "VF8" : "Evo200")
                .vehicleType(type)
                .year(2025)
                .seats(type == VehicleType.CAR ? 5 : 2)
                .frameNumber("FRM-" + suffix)
                .engineNumber("ENG-" + suffix)
                .plateNumber("30A-" + suffix)
                .dailyRate(1_000_000L)
                .hourlyRate(100_000L)
                .status(VehicleStatus.AVAILABLE)
                .pickupAddress("Hanoi")
                .currentLat(lat)
                .currentLng(lng)
                .homeLat(lat)
                .homeLng(lng)
                .location(GEOMETRY_FACTORY.createPoint(new Coordinate(lng, lat)))
                .currentLocationUpdatedAt(LocalDateTime.now())
                .build();
        return vehicleRepository.save(vehicle);
    }

    public Rental createRental(
            Profile renter,
            Vehicle vehicle,
            LocalDateTime startTime,
            LocalDateTime endTime,
            RentalStatus status) {
        Rental rental = Rental.builder()
                .userId(renter.getId())
                .vehicleId(vehicle.getId())
                .ownerId(vehicle.getOwnerId())
                .startTime(startTime)
                .endTime(endTime)
                .totalAmount(500_000L)
                .depositAmount(100_000L)
                .discountAmount(0L)
                .status(status)
                .bufferMinutes(evrent.domain.RentalScheduling.bufferMinutes(vehicle.getVehicleType()))
                .build();
        return rentalRepository.save(rental);
    }
}
