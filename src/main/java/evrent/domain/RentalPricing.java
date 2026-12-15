package evrent.domain;

import evrent.exception.BadRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/** Single source of truth for rental money calculations (VND, whole numbers, HALF_UP rounding). */
public final class RentalPricing {
    public static final int MIN_RENTAL_MINUTES = 60;
    private static final long MINUTES_PER_DAY = 24 * 60;

    private RentalPricing() {
    }

    public static long baseAmount(long hourlyRate, long dailyRate, LocalDateTime start, LocalDateTime end) {
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < MIN_RENTAL_MINUTES) {
            throw new BadRequestException("Thời gian thuê tối thiểu là 60 phút.");
        }
        long days = minutes / MINUTES_PER_DAY;
        long remainingMinutes = minutes % MINUTES_PER_DAY;
        long remainingHours = (remainingMinutes + 59) / 60;
        return days * dailyRate + Math.min(remainingHours * hourlyRate, dailyRate);
    }

    public static long deposit(long finalAmount) {
        return BigDecimal.valueOf(finalAmount).multiply(new BigDecimal("0.2"))
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** {@code amount * percent / 100}, rounded HALF_UP. */
    public static long percentOf(long amount, double percent) {
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Late fee: each started hour after {@code end} costs 1.5 x hourly rate. */
    public static long lateFee(long hourlyRate, LocalDateTime end, LocalDateTime actualReturn) {
        if (!actualReturn.isAfter(end)) {
            return 0;
        }
        long lateMinutes = Duration.between(end, actualReturn).toMinutes();
        long lateHours = Math.max(1, (lateMinutes + 59) / 60);
        return BigDecimal.valueOf(hourlyRate).multiply(new BigDecimal("1.5"))
                .multiply(BigDecimal.valueOf(lateHours))
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
