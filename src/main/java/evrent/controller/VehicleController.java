package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.dto.CreateVehicleRequest;
import evrent.dto.UpdateVehicleRequest;
import evrent.dto.response.ResponseMapper;
import evrent.dto.response.VehicleResponse;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;
import evrent.security.TrackingAuthorizer;
import evrent.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;
    private final ResponseMapper mapper;
    private final TrackingAuthorizer trackingAuthorizer;

    @GetMapping
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> getAllVehicles(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(required = false) LocalDateTime startTime,
            @RequestParam(required = false) LocalDateTime endTime) {
        
        List<Vehicle> vehicles;
        if (ownerId != null) {
            vehicles = vehicleService.getVehiclesByOwner(ownerId);
        } else if (startTime != null && endTime != null) {
            vehicles = vehicleService.getAvailableVehicles(startTime, endTime);
        } else if (status != null) {
            vehicles = vehicleService.getVehiclesByStatus(status);
        } else {
            vehicles = vehicleService.getAllVehicles().stream()
                    .filter(v -> v.getStatus() != VehicleStatus.MAINTENANCE)
                    .toList();
        }
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicles(vehicles)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<VehicleResponse>> getVehicleById(@PathVariable UUID id) {
        Vehicle vehicle = vehicleService.getVehicleById(id);
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicle(vehicle)));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> getMyVehicles() {
        List<Vehicle> vehicles = vehicleService.getMyVehicles();
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicles(vehicles)));
    }

    @GetMapping("/nearby")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> getNearbyVehicles(
            @RequestParam Double lat,
            @RequestParam Double lng,
            @RequestParam(defaultValue = "10.0") Double radiusKm,
            @RequestParam(required = false) LocalDateTime startTime,
            @RequestParam(required = false) LocalDateTime endTime) {
        List<Vehicle> vehicles = vehicleService.getNearbyVehicles(lat, lng, radiusKm, startTime, endTime);
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicles(vehicles)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> createVehicle(@Valid @RequestBody CreateVehicleRequest request) {
        Vehicle created = vehicleService.createVehicle(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(mapper.vehicle(created), "Vehicle created successfully"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicle(
            @PathVariable UUID id, 
            @Valid @RequestBody UpdateVehicleRequest request) {
        Vehicle updated = vehicleService.updateVehicle(id, request);
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicle(updated), "Vehicle updated successfully"));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicleStatus(
            @PathVariable UUID id,
            @RequestParam VehicleStatus status) {
        Vehicle updated = vehicleService.updateVehicleStatus(id, status);
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicle(updated), "Vehicle status updated"));
    }

    @PatchMapping("/{id}/telemetry")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicleTelemetry(
            @PathVariable UUID id,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng) {
        Vehicle updated = vehicleService.updateVehicleLocation(id, lat, lng);
        return ResponseEntity.ok(ApiResponse.success(mapper.vehicle(updated), "Telemetry updated"));
    }

    /** Cấp (hoặc xoay vòng) device key cho thiết bị GPS của xe. Key chỉ hiển thị một lần. */
    @PostMapping("/{id}/device-key")
    public ResponseEntity<ApiResponse<Map<String, String>>> issueDeviceKey(@PathVariable UUID id) {
        String key = trackingAuthorizer.issueDeviceKey(id);
        return ResponseEntity.ok(ApiResponse.success(Map.of("deviceKey", key),
                "Device key issued. Store it now; it will not be shown again."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteVehicle(@PathVariable UUID id) {
        vehicleService.deleteVehicle(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Vehicle deleted successfully"));
    }
}
