package evrent.service;

import evrent.dto.CreateVehicleRequest;
import evrent.dto.UpdateVehicleRequest;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface VehicleService {
    List<Vehicle> getAllVehicles();
    Vehicle getVehicleById(UUID id);
    List<Vehicle> getVehiclesByStatus(VehicleStatus status);
    List<Vehicle> getVehiclesByOwner(UUID ownerId);
    List<Vehicle> getMyVehicles();
    Vehicle createVehicle(CreateVehicleRequest request);
    Vehicle updateVehicle(UUID id, UpdateVehicleRequest request);
    Vehicle updateVehicleStatus(UUID id, VehicleStatus status);
    Vehicle updateVehicleLocation(UUID id, Double lat, Double lng);
    List<Vehicle> getNearbyVehicles(Double lat, Double lng, Double radiusKm, LocalDateTime startTime, LocalDateTime endTime);
    List<Vehicle> getAvailableVehicles(LocalDateTime startTime, LocalDateTime endTime);
    void deleteVehicle(UUID id);
}
