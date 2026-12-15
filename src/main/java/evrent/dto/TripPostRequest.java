package evrent.dto;

import evrent.enums.GenderPreference;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripPostRequest {
    @NotNull
    private TripPostType postType;
    @NotBlank @Size(max = 255)
    private String originName;
    @Size(max = 500)
    private String originAddress;
    @NotNull @DecimalMin("-90") @DecimalMax("90")
    private Double originLat;
    @NotNull @DecimalMin("-180") @DecimalMax("180")
    private Double originLng;
    @NotBlank @Size(max = 255)
    private String destinationName;
    @Size(max = 500)
    private String destinationAddress;
    @NotNull @DecimalMin("-90") @DecimalMax("90")
    private Double destinationLat;
    @NotNull @DecimalMin("-180") @DecimalMax("180")
    private Double destinationLng;
    @Size(max = 10)
    private List<@Valid WaypointDTO> waypoints;
    @NotNull @Future
    private LocalDateTime departureTime;
    private TripVehicleType vehicleType;
    @Size(max = 500)
    private String vehicleDescription;
    @NotNull @Min(1) @Max(50)
    private Integer totalSeats;
    @Min(0) @Max(50)
    private Integer availableSeats;
    @PositiveOrZero
    private Long estimatedCost;
    @Size(max = 500)
    private String costNote;
    @Size(max = 255)
    private String luggageAllowance;
    private GenderPreference genderPreference;
    @Size(max = 20)
    private String driverGender;
    @Size(max = 20)
    private List<@Size(max = 200) String> rideRules;
    @Size(max = 4000)
    private String description;
}
