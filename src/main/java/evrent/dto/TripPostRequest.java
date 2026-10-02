package evrent.dto;

import evrent.enums.GenderPreference;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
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
    private TripPostType postType;
    private String originName;
    private String originAddress;
    private Double originLat;
    private Double originLng;
    private String destinationName;
    private String destinationAddress;
    private Double destinationLat;
    private Double destinationLng;
    private List<WaypointDTO> waypoints;
    private LocalDateTime departureTime;
    private TripVehicleType vehicleType;
    private String vehicleDescription;
    private Integer totalSeats;
    private Integer availableSeats;
    private Long estimatedCost;
    private String costNote;
    private String luggageAllowance;
    private GenderPreference genderPreference;
    private String driverGender;
    private List<String> rideRules;
    private String description;
}
