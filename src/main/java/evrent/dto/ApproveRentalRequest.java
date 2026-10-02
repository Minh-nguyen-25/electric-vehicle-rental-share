package evrent.dto;

import lombok.Data;

@Data
public class ApproveRentalRequest {
    private String pickupLocation;
    private String returnLocation;
    private String notes;
}
