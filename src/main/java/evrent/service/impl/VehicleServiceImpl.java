package evrent.service.impl;

import evrent.dto.CreateVehicleRequest;
import evrent.dto.UpdateVehicleRequest;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import evrent.security.SecurityUtils;
import evrent.service.RedisGeoService;
import evrent.service.RoutingService;
import evrent.service.VehicleService;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;
    private final RentalRepository rentalRepository;
    private final SecurityUtils securityUtils;
    private final RedisGeoService redisGeoService;
    private final RoutingService routingService;

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Vehicle getVehicleById(UUID id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByStatus(VehicleStatus status) {
        return vehicleRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByOwner(UUID ownerId) {
        return vehicleRepository.findByOwnerId(ownerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getMyVehicles() {
        securityUtils.requireOwnerOrAdmin();
        if (securityUtils.isAdmin()) {
            return vehicleRepository.findAll();
        }
        return vehicleRepository.findByOwnerId(securityUtils.currentProfileId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getAvailableVehicles(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null || endTime == null || startTime.isAfter(endTime)) {
            throw new BadRequestException("Thời gian không hợp lệ");
        }
        if (startTime.isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Không thể chọn thời gian trong quá khứ");
        }
        
        // One query for every blocked vehicle instead of one query per vehicle.
        Set<UUID> blocked = new HashSet<>(rentalRepository.findVehicleIdsBlockedBetween(startTime, endTime));
        return vehicleRepository.findAll().stream()
                .filter(v -> v.getStatus() != VehicleStatus.MAINTENANCE)
                .filter(v -> !blocked.contains(v.getId()))
                .toList();
    }

    @Override
    public Vehicle createVehicle(CreateVehicleRequest request) {
        securityUtils.requireOwnerOrAdmin();
        UUID ownerId = securityUtils.isAdmin() && request.getOwnerId() != null
                ? request.getOwnerId()
                : securityUtils.currentProfileId();

        Vehicle vehicle = Vehicle.builder()
                .ownerId(ownerId)
                .brand(request.getBrand())
                .model(request.getModel())
                .vehicleType(request.getVehicleType() != null ? request.getVehicleType() : VehicleType.CAR)
                .year(request.getYear() != null ? request.getYear() : 2024)
                .seats(request.getSeats() != null ? request.getSeats() : 2)
                .frameNumber(request.getFrameNumber())
                .engineNumber(request.getEngineNumber())
                .plateNumber(request.getPlateNumber())
                .batteryCapacity(request.getBatteryCapacity())
                .rangeKm(request.getRangeKm())
                .dailyRate(request.getDailyRate())
                .hourlyRate(request.getHourlyRate())
                .status(VehicleStatus.AVAILABLE)
                .conditionNotes(request.getConditionNotes())
                .description(request.getDescription())
                .pickupAddress(request.getPickupAddress())
                .imageUrl(request.getImageUrl())
                .images(request.getImages() != null ? request.getImages() : new ArrayList<>())
                .currentLat(request.getCurrentLat() != null ? request.getCurrentLat() : 21.028511)
                .currentLng(request.getCurrentLng() != null ? request.getCurrentLng() : 105.804817)
                .homeLat(request.getCurrentLat() != null ? request.getCurrentLat() : 21.028511)
                .homeLng(request.getCurrentLng() != null ? request.getCurrentLng() : 105.804817)
                .location(createPoint(request.getCurrentLat() != null ? request.getCurrentLat() : 21.028511, request.getCurrentLng() != null ? request.getCurrentLng() : 105.804817))
                .currentLocationUpdatedAt(LocalDateTime.now())
                .build();

        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        
        // Sync to Redis
        if (savedVehicle.getCurrentLat() != null && savedVehicle.getCurrentLng() != null) {
            redisGeoService.addVehicleLocation(savedVehicle.getId().toString(), savedVehicle.getCurrentLat(), savedVehicle.getCurrentLng());
        }
        
        return savedVehicle;
    }

    @Override
    public Vehicle updateVehicle(UUID id, UpdateVehicleRequest request) {
        Vehicle vehicle = getVehicleById(id);
        ensureVehicleOwnerOrAdmin(vehicle);

        vehicle.setBrand(request.getBrand());
        vehicle.setModel(request.getModel());
        if (request.getVehicleType() != null) {
            vehicle.setVehicleType(request.getVehicleType());
        }
        if (request.getYear() != null) {
            vehicle.setYear(request.getYear());
        }
        if (request.getSeats() != null) {
            vehicle.setSeats(request.getSeats());
        }
        if (request.getFrameNumber() != null) {
            vehicle.setFrameNumber(request.getFrameNumber());
        }
        if (request.getEngineNumber() != null) {
            vehicle.setEngineNumber(request.getEngineNumber());
        }
        vehicle.setPlateNumber(request.getPlateNumber());
        vehicle.setBatteryCapacity(request.getBatteryCapacity());
        vehicle.setRangeKm(request.getRangeKm());
        vehicle.setDailyRate(request.getDailyRate());
        vehicle.setHourlyRate(request.getHourlyRate());
        vehicle.setConditionNotes(request.getConditionNotes());
        vehicle.setDescription(request.getDescription());
        vehicle.setPickupAddress(request.getPickupAddress());
        if (request.getStatus() != null && request.getStatus() != vehicle.getStatus()) {
            if (!request.isForceStatusChange()) {
                boolean hasActiveRentals = rentalRepository.findByVehicleId(vehicle.getId()).stream()
                        .anyMatch(r -> r.getStatus() == RentalStatus.AWAITING_PAYMENT || 
                                       r.getStatus() == RentalStatus.PENDING_APPROVAL || 
                                       (r.getStatus() == RentalStatus.APPROVED && r.getEndTime().isAfter(LocalDateTime.now())));
                if (hasActiveRentals) {
                    throw new BadRequestException("ACTIVE_RENTAL_WARNING");
                }
            }
            vehicle.setStatus(request.getStatus());
        }
        if (request.getImageUrl() != null && !request.getImageUrl().isEmpty()) {
            vehicle.setImageUrl(request.getImageUrl());
        }
        if (request.getImages() != null) {
            vehicle.setImages(request.getImages());
        }
        if (request.getCurrentLat() != null) vehicle.setCurrentLat(request.getCurrentLat());
        if (request.getCurrentLng() != null) vehicle.setCurrentLng(request.getCurrentLng());
        if (vehicle.getCurrentLat() != null && vehicle.getCurrentLng() != null) {
            vehicle.setLocation(createPoint(vehicle.getCurrentLat(), vehicle.getCurrentLng()));
        }
        
        vehicle.setUpdatedAt(LocalDateTime.now());
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        
        // Sync to Redis
        if (savedVehicle.getCurrentLat() != null && savedVehicle.getCurrentLng() != null) {
            redisGeoService.addVehicleLocation(savedVehicle.getId().toString(), savedVehicle.getCurrentLat(), savedVehicle.getCurrentLng());
        }
        
        return savedVehicle;
    }

    @Override
    public Vehicle updateVehicleStatus(UUID id, VehicleStatus status) {
        Vehicle vehicle = getVehicleById(id);
        ensureVehicleOwnerOrAdmin(vehicle);
        vehicle.setStatus(status);
        return vehicleRepository.save(vehicle);
    }

    @Override
    public Vehicle updateVehicleLocation(UUID id, Double lat, Double lng) {
        Vehicle vehicle = getVehicleById(id);
        ensureVehicleOwnerOrAdmin(vehicle);
        vehicle.setCurrentLat(lat);
        vehicle.setCurrentLng(lng);
        vehicle.setLocation(createPoint(lat, lng));
        vehicle.setCurrentLocationUpdatedAt(LocalDateTime.now());
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        
        // Sync to Redis
        redisGeoService.addVehicleLocation(savedVehicle.getId().toString(), lat, lng);
        
        return savedVehicle;
    }

    private Point createPoint(Double lat, Double lng) {
        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        return geometryFactory.createPoint(new Coordinate(lng, lat)); // Note: Coordinate is (x, y) i.e. (lng, lat)
    }

    @Override
    public void deleteVehicle(UUID id) {
        Vehicle vehicle = getVehicleById(id);
        ensureVehicleOwnerOrAdmin(vehicle);
        vehicleRepository.delete(vehicle);
        redisGeoService.removeVehicleLocation(id.toString());
    }

    @Override
    public List<Vehicle> getNearbyVehicles(Double lat, Double lng, Double radiusKm, LocalDateTime startTime, LocalDateTime endTime) {
        // Step 1: Use Redis (straight-line) with a larger radius to get candidates (x1.5)
        List<String> nearbyIds = redisGeoService.findNearbyVehicles(lat, lng, radiusKm * 1.5);
        if (nearbyIds.isEmpty()) return new ArrayList<>();
        
        List<UUID> uuids = nearbyIds.stream().map(UUID::fromString).toList();
        List<Vehicle> candidateVehicles = vehicleRepository.findAllById(uuids);
        
        // Filter out vehicles that don't have currentLat/currentLng or are in maintenance
        candidateVehicles = candidateVehicles.stream()
            .filter(v -> v.getCurrentLat() != null && v.getCurrentLng() != null)
            .filter(v -> v.getStatus() != VehicleStatus.MAINTENANCE)
            .toList();

        if (startTime != null && endTime != null) {
            Set<UUID> blocked = new HashSet<>(rentalRepository.findVehicleIdsBlockedBetween(startTime, endTime));
            candidateVehicles = candidateVehicles.stream()
                .filter(v -> !blocked.contains(v.getId()))
                .toList();
        }

        if (candidateVehicles.isEmpty()) return new ArrayList<>();

        // Step 2: Extract destination coordinates for OSRM
        List<double[]> destinations = candidateVehicles.stream()
            .map(v -> new double[]{v.getCurrentLat(), v.getCurrentLng()})
            .toList();

        // Step 3: Call RoutingService
        List<Double> actualDistances = routingService.getDrivingDistances(lat, lng, destinations);

        // Step 4: Filter and attach distances
        List<Vehicle> finalVehicles = new ArrayList<>();
        for (int i = 0; i < candidateVehicles.size(); i++) {
            Vehicle v = candidateVehicles.get(i);
            Double actualDist = actualDistances.get(i);
            
            // Only keep if the actual driving distance is within the original requested radius
            if (actualDist <= radiusKm) {
                v.setDistanceKm(actualDist);
                finalVehicles.add(v);
            }
        }

        // Sort by actual distance ascending
        finalVehicles.sort((v1, v2) -> Double.compare(v1.getDistanceKm(), v2.getDistanceKm()));

        return finalVehicles;
    }

    private void ensureVehicleOwnerOrAdmin(Vehicle vehicle) {
        securityUtils.requireOwnerOrAdmin();
        if (!securityUtils.isAdmin() && !securityUtils.currentProfileId().equals(vehicle.getOwnerId())) {
            throw new AccessDeniedException("Bạn không có quyền quản lý xe này.");
        }
    }
}
