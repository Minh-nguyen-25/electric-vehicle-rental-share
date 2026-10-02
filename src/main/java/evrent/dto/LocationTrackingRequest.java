package evrent.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class LocationTrackingRequest {

    @NotNull(message = "vehicleId không được để trống")
    private UUID vehicleId;

    @NotNull(message = "latitude không được để trống")
    @DecimalMin(value = "-90.0", message = "Latitude phải >= -90")
    @DecimalMax(value = "90.0", message = "Latitude phải <= 90")
    private Double latitude;

    @NotNull(message = "longitude không được để trống")
    @DecimalMin(value = "-180.0", message = "Longitude phải >= -180")
    @DecimalMax(value = "180.0", message = "Longitude phải <= 180")
    private Double longitude;

    // Optional: tốc độ (km/h) và phần trăm pin
    private Double speedKmh;
    private Integer batteryPercent;
}
