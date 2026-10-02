package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Payload được broadcast ra WebSocket topic /topic/vehicles
 * và cũng được publish vào Redis Pub/Sub channel.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationTrackingResponse {

    private UUID vehicleId;
    private Double latitude;
    private Double longitude;
    private Double speedKmh;
    private Integer batteryPercent;
    private Instant timestamp;
}
