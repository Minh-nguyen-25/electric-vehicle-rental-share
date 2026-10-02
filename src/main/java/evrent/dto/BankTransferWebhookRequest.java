package evrent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class BankTransferWebhookRequest {
    @NotBlank
    private String transactionId;

    @NotBlank
    private String transferContent;

    @NotNull
    private Long amount;
}
