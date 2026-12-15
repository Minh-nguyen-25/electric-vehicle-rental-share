package evrent.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportedUserResponse {
    private UUID userId;
    private String fullName;
    private String email;
    private String phone;
    private String role;
    private long reportCount;
    private boolean banned;
    private List<String> reasons;
}
