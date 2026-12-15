package evrent.ops;

import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.enums.CommissionStatus;
import evrent.repository.CommissionInvoiceRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P7: a missing invoice is 404 and another owner's invoice is 403 (both were 500). */
class CommissionInvoiceAccessTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired CommissionInvoiceRepository invoiceRepository;

    @Test
    void missingInvoiceIs404AndForeignInvoiceIs403AndPaidInvoiceNeedsNoPayOS() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile other = auth.createVerifiedOwner();
        CommissionInvoice invoice = invoiceRepository.save(CommissionInvoice.builder()
                .ownerId(owner.getId()).month(1).year(2026).totalRevenue(1_000_000L).commissionRate(0.15)
                .commissionAmount(150_000L).orderCode(invoiceRepository.nextOrderCode())
                .status(CommissionStatus.PAID).build());

        mockMvc.perform(get("/commissions/{id}", UUID.randomUUID()).header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/commissions/{id}", invoice.getId()).header("Authorization", auth.bearerToken(other)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/commissions/{id}", invoice.getId()).header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoice.id").value(invoice.getId().toString()))
                .andExpect(jsonPath("$.data.payOS").doesNotExist());
    }
}
