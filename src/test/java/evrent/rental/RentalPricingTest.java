package evrent.rental;

import evrent.domain.RentalPricing;
import evrent.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RentalPricingTest {
    private static final long HOURLY = 50_000;
    private static final long DAILY = 300_000;
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 1, 8, 0);

    private long price(long minutes) {
        return RentalPricing.baseAmount(HOURLY, DAILY, START, START.plusMinutes(minutes));
    }

    @Test
    void below60MinutesIsRejected() {
        BadRequestException ex = assertThrows(BadRequestException.class, () -> price(59));
        assertEquals("Thời gian thuê tối thiểu là 60 phút.", ex.getMessage());
    }

    @Test
    void exactly60MinutesIsOneHour() {
        assertEquals(50_000, price(60));
    }

    @Test
    void partialHourIsRoundedUp() {
        assertEquals(100_000, price(61));
    }

    @Test
    void hourlyPartIsCappedAtDailyRate() {
        assertEquals(300_000, price(7 * 60));
    }

    @Test
    void dayPlusPartialHour() {
        assertEquals(350_000, price(24 * 60 + 30));
    }

    @Test
    void depositRoundsHalfUp() {
        assertEquals(66_667, RentalPricing.deposit(333_333));
    }

    @Test
    void percentDiscountUsesExactDecimalRounding() {
        assertEquals(33_333, RentalPricing.percentOf(333_330, 10.0));
        assertEquals(1, RentalPricing.percentOf(5, 15.0)); // 0.75 -> 1 (HALF_UP)
        assertEquals(0, RentalPricing.percentOf(0, 50.0));
    }

    @Test
    void lateFeeIsCeilHoursTimesOneAndHalfHourlyRate() {
        LocalDateTime end = START.plusHours(5);
        assertEquals(0, RentalPricing.lateFee(HOURLY, end, end));
        assertEquals(0, RentalPricing.lateFee(HOURLY, end, end.minusMinutes(30)));
        assertEquals(75_000, RentalPricing.lateFee(HOURLY, end, end.plusMinutes(1)));
        assertEquals(150_000, RentalPricing.lateFee(HOURLY, end, end.plusMinutes(61)));
        assertEquals(1_499, RentalPricing.lateFee(999, end, end.plusMinutes(60))); // 1498.5 -> 1499 (HALF_UP)
    }
}
