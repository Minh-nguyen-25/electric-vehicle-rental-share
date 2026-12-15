package evrent.ops;

import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.repository.CommissionInvoiceRepository;
import evrent.service.CommissionService;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P6-6: commission generation is idempotent per owner and month; order codes come from a DB sequence. */
class CommissionGenerationTest extends AbstractIntegrationTest {

    @Autowired CommissionService commissionService;
    @Autowired CommissionInvoiceRepository invoiceRepository;
    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;

    @Test
    void generatingTwiceKeepsOneInvoicePerOwnerWithDistinctSequenceCodes() {
        YearMonth month = YearMonth.now();
        Profile a = auth.createVerifiedOwner();
        Profile b = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        for (Profile owner : List.of(a, b)) {
            Vehicle v = data.createVehicle(owner, VehicleType.SCOOTER);
            data.createRental(renter, v, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2), RentalStatus.COMPLETED);
        }

        commissionService.generateMonthlyCommissions(month.getMonthValue(), month.getYear());
        commissionService.generateMonthlyCommissions(month.getMonthValue(), month.getYear());

        CommissionInvoice ia = invoiceRepository.findByOwnerIdAndMonthAndYear(a.getId(), month.getMonthValue(), month.getYear()).orElseThrow();
        CommissionInvoice ib = invoiceRepository.findByOwnerIdAndMonthAndYear(b.getId(), month.getMonthValue(), month.getYear()).orElseThrow();
        assertNotEquals(ia.getOrderCode(), ib.getOrderCode());
        assertTrue(ia.getOrderCode() >= 100000 && ia.getOrderCode() <= 9007199254740991L);
        assertEquals(1, invoiceRepository.findAll().stream()
                .filter(i -> i.getOwnerId().equals(a.getId()) && i.getMonth() == month.getMonthValue()).count());
        assertEquals(Math.round(ia.getTotalRevenue() * 0.15), ia.getCommissionAmount());
    }
}
