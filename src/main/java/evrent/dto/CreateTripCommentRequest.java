package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTripCommentRequest(@NotBlank @Size(max = 2000) String content) {
}
