package evrent.domain;

import evrent.entity.Coupon;
import evrent.enums.DiscountType;
import evrent.exception.BadRequestException;

import java.time.LocalDateTime;
import java.util.Locale;

/** The one definition of when a coupon applies and how much it takes off. */
public final class CouponRules {

    private CouponRules() {
    }

    /** Codes are stored upper-case; blank means "no coupon". */
    public static String normalizeCode(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isUsable(Coupon coupon, long orderAmount, LocalDateTime now) {
        return problem(coupon, orderAmount, now) == null;
    }

    /** Throws a user-facing 400 explaining why the coupon cannot be used. */
    public static void requireUsable(Coupon coupon, long orderAmount, LocalDateTime now) {
        String problem = problem(coupon, orderAmount, now);
        if (problem != null) {
            throw new BadRequestException(problem);
        }
    }

    /** Discount for an order, capped by maxDiscount and by the order itself. */
    public static long discount(Coupon coupon, long orderAmount) {
        if (coupon == null) {
            return 0L;
        }
        long discount = coupon.getDiscountType() == DiscountType.PERCENT
                ? RentalPricing.percentOf(orderAmount, coupon.getDiscountValue())
                : Math.round(coupon.getDiscountValue());
        if (coupon.getMaxDiscount() != null && coupon.getMaxDiscount() > 0) {
            discount = Math.min(discount, coupon.getMaxDiscount());
        }
        return Math.max(0L, Math.min(discount, orderAmount));
    }

    private static String problem(Coupon coupon, long orderAmount, LocalDateTime now) {
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            return "Mã giảm giá chưa được kích hoạt.";
        }
        if (coupon.getValidUntil() != null && now.isAfter(coupon.getValidUntil())) {
            return "Mã giảm giá đã hết hạn.";
        }
        if (coupon.getMinAmount() != null && orderAmount < coupon.getMinAmount()) {
            return "Số tiền đơn hàng chưa đạt yêu cầu tối thiểu: " + coupon.getMinAmount();
        }
        if (coupon.getMaxUses() != null && coupon.getMaxUses() > 0 && coupon.getUsedCount() >= coupon.getMaxUses()) {
            return "Mã giảm giá đã hết lượt sử dụng.";
        }
        return null;
    }
}
