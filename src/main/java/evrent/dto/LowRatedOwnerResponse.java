package evrent.dto;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LowRatedOwnerResponse {
    private UUID ownerId;
    private String fullName;
    private String email;
    private String phone;
    private String companyName;
    private double averageRating;
    private long reviewCount;
    private boolean banned;
}
