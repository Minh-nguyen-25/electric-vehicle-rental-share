package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WaypointDTO {
    @Size(max = 255)
    private String name;
    @Size(max = 500)
    private String address;
    @NotNull @DecimalMin("-90") @DecimalMax("90")
    private Double lat;
    @NotNull @DecimalMin("-180") @DecimalMax("180")
    private Double lng;
}
