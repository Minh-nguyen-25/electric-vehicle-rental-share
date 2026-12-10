package evrent.payment;

import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "app.bank-transfer.webhook-secret=")
class BankTransferWebhookBlankSecretTest extends AbstractIntegrationTest {

    private static final String BODY =
            "{\"transactionId\":\"TX-1\",\"transferContent\":\"EVRENT EVR000000000000\",\"amount\":1}";

    @Test
    void blankSecretConfigRejectsAllWebhooks() throws Exception {
        mockMvc.perform(post("/payments/webhook/bank-transfer")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)
                .header("X-Webhook-Secret", "")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/payments/webhook/bank-transfer")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
    }
}
