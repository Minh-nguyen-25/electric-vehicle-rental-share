package evrent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerRevenueResponse {
    private UUID ownerId;
    private String ownerName;
    private String ownerEmail;
    private String companyName;
    private Long revenue;
    private Long commission;
    private String status; // PENDING, PAID, OVERDUE, or null if no invoice yet
}
