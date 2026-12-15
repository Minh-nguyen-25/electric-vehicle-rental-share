package evrent.coupon;

import evrent.domain.CouponRules;
import evrent.entity.Coupon;
import evrent.enums.DiscountType;
import evrent.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CouponRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 6, 1, 12, 0);

    private Coupon coupon(DiscountType type, double value) {
        return Coupon.builder().code("X").discountType(type).discountValue(value).usedCount(0).isActive(true).build();
    }

    @Test
    void percentDiscountIsCappedByMaxDiscountAndNeverExceedsTheOrder() {
        Coupon c = coupon(DiscountType.PERCENT, 15);
        assertEquals(150_000, CouponRules.discount(c, 1_000_000));
        c.setMaxDiscount(100_000L);
        assertEquals(100_000, CouponRules.discount(c, 1_000_000));
        Coupon fixed = coupon(DiscountType.FIXED, 500_000);
        assertEquals(200_000, CouponRules.discount(fixed, 200_000));
        assertEquals(0, CouponRules.discount(null, 200_000));
    }

    @Test
    void validityWindowMinimumAmountAndUsesAreAllChecked() {
        Coupon c = coupon(DiscountType.PERCENT, 10);
        assertTrue(CouponRules.isUsable(c, 0, NOW));
        c.setValidFrom(NOW.plusDays(1));
        assertEquals("Mã giảm giá chưa được kích hoạt.",
                assertThrows(BadRequestException.class, () -> CouponRules.requireUsable(c, 0, NOW)).getMessage());
        c.setValidFrom(null);
        c.setValidUntil(NOW.minusSeconds(1));
        assertFalse(CouponRules.isUsable(c, 0, NOW));
        c.setValidUntil(null);
        c.setMinAmount(100_000L);
        assertFalse(CouponRules.isUsable(c, 99_999, NOW));
        assertTrue(CouponRules.isUsable(c, 100_000, NOW));
        c.setMaxUses(2);
        c.setUsedCount(2);
        assertFalse(CouponRules.isUsable(c, 100_000, NOW));
    }

    @Test
    void codesAreTrimmedAndUpperCasedAndBlankMeansNone() {
        assertEquals("SUMMER10", CouponRules.normalizeCode("  summer10 "));
        assertNull(CouponRules.normalizeCode("   "));
        assertNull(CouponRules.normalizeCode(null));
    }
}
