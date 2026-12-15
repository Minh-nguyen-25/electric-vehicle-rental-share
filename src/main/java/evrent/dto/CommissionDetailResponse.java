package evrent.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommissionDetailResponse {
    private UUID invoiceId;
    private UUID ownerId;
    private String ownerName;
    private String ownerEmail;
    private int month;
    private int year;
    private long totalRevenue;
    private double commissionRate;
    private long commissionAmount;
    private String status;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
}
