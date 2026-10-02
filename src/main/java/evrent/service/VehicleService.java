package evrent.service;

import evrent.dto.CreateVehicleRequest;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;

import java.util.List;
import java.util.UUID;

public interface VehicleService {
    List<Vehicle> getAllVehicles();
    Vehicle getVehicleById(UUID id);
    List<Vehicle> getVehiclesByStatus(VehicleStatus status);
    List<Vehicle> getVehiclesByOwner(UUID ownerId);
    List<Vehicle> getMyVehicles();
    Vehicle createVehicle(CreateVehicleRequest request);
    Vehicle updateVehicle(UUID id, evrent.dto.UpdateVehicleRequest request);
    Vehicle updateVehicleStatus(UUID id, VehicleStatus status);
    Vehicle updateVehicleLocation(UUID id, Double lat, Double lng);
    List<Vehicle> getNearbyVehicles(Double lat, Double lng, Double radiusKm, java.time.LocalDateTime startTime, java.time.LocalDateTime endTime);
    List<Vehicle> getAvailableVehicles(java.time.LocalDateTime startTime, java.time.LocalDateTime endTime);
    void deleteVehicle(UUID id);
}
