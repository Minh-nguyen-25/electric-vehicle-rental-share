package evrent.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BanUserRequest {
    private String reason;
}
