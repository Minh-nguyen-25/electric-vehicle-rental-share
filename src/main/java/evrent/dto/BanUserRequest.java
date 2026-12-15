package evrent.dto;

import jakarta.validation.constraints.*;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BanUserRequest {
    @NotBlank
    @Size(max = 500)
    private String reason;
}
