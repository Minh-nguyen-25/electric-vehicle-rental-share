package evrent.dto;

import evrent.enums.VehicleType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class CreateVehicleRequest {
    // Admin can set ownerId explicitly. OWNER accounts are assigned from JWT.
    private UUID ownerId;

    @NotBlank(message = "Brand is required")
    private String brand;

    @NotBlank(message = "Model is required")
    private String model;

    private VehicleType vehicleType;
    @NotNull(message = "Year is required")
    private Integer year;

    @NotNull(message = "Seats is required")
    @Min(value = 1, message = "Seats must be at least 1")
    private Integer seats;

    @NotBlank(message = "Frame number is required")
    private String frameNumber;

    @NotBlank(message = "Engine number is required")
    private String engineNumber;

    @NotBlank(message = "Plate number is required")
    private String plateNumber;

    private Double batteryCapacity;
    private Integer rangeKm;

    @NotNull(message = "Daily rate is required")
    @Min(value = 0, message = "Daily rate must be non-negative")
    private Long dailyRate;

    @NotNull(message = "Hourly rate is required")
    @Min(value = 0, message = "Hourly rate must be non-negative")
    private Long hourlyRate;

    @NotBlank(message = "Condition notes is required")
    private String conditionNotes;

    @NotBlank(message = "Description is required")
    private String description;

    @NotBlank(message = "Pickup address is required")
    private String pickupAddress;
    private String imageUrl;
    private List<String> images;

    private Double currentLat;
    private Double currentLng;
}
