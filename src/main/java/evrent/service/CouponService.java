package evrent.service;

import evrent.dto.CreateCouponRequest;
import evrent.entity.Coupon;

import java.util.List;

public interface CouponService {
    List<Coupon> getAllCoupons();
    List<Coupon> getAvailableCoupons(Long orderAmount);
    Coupon getCouponByCode(String code);
    Coupon createCoupon(CreateCouponRequest request);
    Coupon validateCoupon(String code, Long orderAmount);
}
